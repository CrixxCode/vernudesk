package com.vernudesk.assistant.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The assistant's own limits (ADR-0013 section 3, VD-050), so that one person or organization
 * cannot use up the free quota of everyone, and the backend never reaches Google's 429:
 * questions a day for each member of an organization, questions a day for each organization, and
 * a global cap per minute and per day.
 *
 * <p>Days end at midnight Pacific time, when Google resets the free daily quota; minutes are
 * fixed windows. The counters live in memory: a restart sets them to zero, which is acceptable
 * with a single instance (ADR-0013, Consequences). A question counts against every limit at once
 * or against none, and only after the member has been authorized, so that nobody outside an
 * organization can spend its questions.
 */
@Component
class AssistantLimits {

	/** The zone of Google's daily quota reset. */
	static final ZoneId QUOTA_ZONE = ZoneId.of("America/Los_Angeles");

	private final Settings settings;
	private final Clock clock;

	private LocalDate day;
	private final Map<MemberKey, Integer> perMember = new HashMap<>();
	private final Map<UUID, Integer> perOrganization = new HashMap<>();
	private int globalToday;
	private long minute;
	private int globalThisMinute;

	@Autowired
	AssistantLimits(@Value("${vernudesk.assistant.limits.per-member-per-day}") int perMemberPerDay,
			@Value("${vernudesk.assistant.limits.per-organization-per-day}") int perOrganizationPerDay,
			@Value("${vernudesk.assistant.limits.global-per-minute}") int globalPerMinute,
			@Value("${vernudesk.assistant.limits.global-per-day}") int globalPerDay) {
		this(new Settings(perMemberPerDay, perOrganizationPerDay, globalPerMinute, globalPerDay), Clock.systemUTC());
	}

	AssistantLimits(Settings settings, Clock clock) {
		this.settings = settings;
		this.clock = clock;
	}

	/**
	 * Counts one question of the member against every limit, or throws without counting it.
	 *
	 * @throws AssistantLimitExceededException with the first limit reached and when it frees up
	 */
	synchronized void acquire(UUID organizationId, UUID userId) {
		var now = clock.instant();
		roll(now);
		var member = new MemberKey(organizationId, userId);
		if (perMember.getOrDefault(member, 0) >= settings.perMemberPerDay()) {
			throw new AssistantLimitExceededException(Limit.MEMBER_DAILY, nextDay(now));
		}
		if (perOrganization.getOrDefault(organizationId, 0) >= settings.perOrganizationPerDay()) {
			throw new AssistantLimitExceededException(Limit.ORGANIZATION_DAILY, nextDay(now));
		}
		if (globalToday >= settings.globalPerDay()) {
			throw new AssistantLimitExceededException(Limit.GLOBAL_DAILY, nextDay(now));
		}
		if (globalThisMinute >= settings.globalPerMinute()) {
			throw new AssistantLimitExceededException(Limit.GLOBAL_MINUTE,
					Instant.ofEpochSecond((minute + 1) * 60));
		}
		perMember.merge(member, 1, Integer::sum);
		perOrganization.merge(organizationId, 1, Integer::sum);
		globalToday++;
		globalThisMinute++;
	}

	/** Starts new counters when the day or the minute has changed since the last question. */
	private void roll(Instant now) {
		var today = LocalDate.ofInstant(now, QUOTA_ZONE);
		if (!today.equals(day)) {
			day = today;
			perMember.clear();
			perOrganization.clear();
			globalToday = 0;
		}
		var thisMinute = now.getEpochSecond() / 60;
		if (thisMinute != minute) {
			minute = thisMinute;
			globalThisMinute = 0;
		}
	}

	private static Instant nextDay(Instant now) {
		return LocalDate.ofInstant(now, QUOTA_ZONE).plusDays(1).atStartOfDay(QUOTA_ZONE).toInstant();
	}

	/** The limits, each at least one question. */
	record Settings(int perMemberPerDay, int perOrganizationPerDay, int globalPerMinute, int globalPerDay) {

		Settings {
			if (perMemberPerDay < 1 || perOrganizationPerDay < 1 || globalPerMinute < 1 || globalPerDay < 1) {
				throw new IllegalArgumentException("Every assistant limit must allow at least one question");
			}
		}
	}

	enum Limit {
		MEMBER_DAILY, ORGANIZATION_DAILY, GLOBAL_MINUTE, GLOBAL_DAILY
	}

	private record MemberKey(UUID organizationId, UUID userId) {
	}
}
