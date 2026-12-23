package com.vernudesk.assistant.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.vernudesk.assistant.internal.AssistantLimits.Limit;
import com.vernudesk.assistant.internal.AssistantLimits.Settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * The assistant's own limits (ADR-0013 section 3): per member and day, per organization and day,
 * and global per minute and per day; days end at midnight Pacific time and a refused question
 * counts against nothing.
 */
class AssistantLimitsTests {

	private static final ZoneId PACIFIC = ZoneId.of("America/Los_Angeles");
	private static final UUID ALPHA = UUID.randomUUID();
	private static final UUID BETA = UUID.randomUUID();

	private final MutableClock clock = new MutableClock(at(2026, 12, 23, 10, 0, 0));

	@Test
	void aMemberHasTheirOwnDailyLimitInEachOrganization() {
		var limits = limits(new Settings(2, 100, 100, 1000));
		var ana = UUID.randomUUID();
		limits.acquire(ALPHA, ana);
		limits.acquire(ALPHA, ana);

		var refused = assertThrows(AssistantLimitExceededException.class, () -> limits.acquire(ALPHA, ana));

		assertEquals(Limit.MEMBER_DAILY, refused.limit());
		assertEquals(at(2026, 12, 24, 0, 0, 0), refused.retryAt(), "the next midnight Pacific time");
		limits.acquire(ALPHA, UUID.randomUUID());
		limits.acquire(BETA, ana);
	}

	@Test
	void anOrganizationHasADailyLimitForAllItsMembers() {
		var limits = limits(new Settings(100, 3, 100, 1000));
		for (int i = 0; i < 3; i++) {
			limits.acquire(ALPHA, UUID.randomUUID());
		}

		var refused = assertThrows(AssistantLimitExceededException.class,
				() -> limits.acquire(ALPHA, UUID.randomUUID()));

		assertEquals(Limit.ORGANIZATION_DAILY, refused.limit());
		limits.acquire(BETA, UUID.randomUUID());
	}

	@Test
	void theGlobalCapPerMinuteFreesUpAtTheNextMinute() {
		var limits = limits(new Settings(100, 100, 2, 1000));
		clock.set(at(2026, 12, 23, 10, 15, 20));
		limits.acquire(ALPHA, UUID.randomUUID());
		limits.acquire(BETA, UUID.randomUUID());

		var refused = assertThrows(AssistantLimitExceededException.class,
				() -> limits.acquire(UUID.randomUUID(), UUID.randomUUID()));

		assertEquals(Limit.GLOBAL_MINUTE, refused.limit());
		assertEquals(at(2026, 12, 23, 10, 16, 0), refused.retryAt());
		clock.set(at(2026, 12, 23, 10, 16, 0));
		limits.acquire(ALPHA, UUID.randomUUID());
	}

	@Test
	void theGlobalCapPerDayCoversEveryOrganization() {
		var limits = limits(new Settings(100, 100, 100, 2));
		limits.acquire(ALPHA, UUID.randomUUID());
		limits.acquire(BETA, UUID.randomUUID());

		var refused = assertThrows(AssistantLimitExceededException.class,
				() -> limits.acquire(UUID.randomUUID(), UUID.randomUUID()));

		assertEquals(Limit.GLOBAL_DAILY, refused.limit());
	}

	@Test
	void theDayEndsAtMidnightPacificTimeNotUtc() {
		var limits = limits(new Settings(1, 100, 100, 1000));
		var ana = UUID.randomUUID();
		// 23:30 in Los Angeles is already the next day in UTC: still the same quota day.
		clock.set(at(2026, 12, 23, 23, 30, 0));
		limits.acquire(ALPHA, ana);
		clock.set(at(2026, 12, 23, 23, 59, 59));
		assertThrows(AssistantLimitExceededException.class, () -> limits.acquire(ALPHA, ana));

		clock.set(at(2026, 12, 24, 0, 0, 0));
		limits.acquire(ALPHA, ana);
	}

	@Test
	void aRefusedQuestionCountsAgainstNothing() {
		var limits = limits(new Settings(1, 2, 100, 1000));
		var ana = UUID.randomUUID();
		limits.acquire(ALPHA, ana);
		for (int i = 0; i < 5; i++) {
			assertThrows(AssistantLimitExceededException.class, () -> limits.acquire(ALPHA, ana));
		}

		limits.acquire(ALPHA, UUID.randomUUID());
	}

	@Test
	void everyLimitAllowsAtLeastOneQuestion() {
		assertThrows(IllegalArgumentException.class, () -> new Settings(0, 1, 1, 1));
		assertThrows(IllegalArgumentException.class, () -> new Settings(1, 1, 1, -1));
	}

	private AssistantLimits limits(Settings settings) {
		return new AssistantLimits(settings, clock);
	}

	private static Instant at(int year, int month, int day, int hour, int minute, int second) {
		return ZonedDateTime.of(year, month, day, hour, minute, second, 0, PACIFIC).toInstant();
	}

	private static final class MutableClock extends Clock {

		private Instant now;

		MutableClock(Instant now) {
			this.now = now;
		}

		void set(Instant now) {
			this.now = now;
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return now;
		}
	}
}
