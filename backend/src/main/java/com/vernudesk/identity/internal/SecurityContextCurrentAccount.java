package com.vernudesk.identity.internal;

import java.util.Optional;
import java.util.UUID;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import com.vernudesk.identity.CurrentAccount;

/** Reads the account from the security context that the session restored for this request. */
@Component
class SecurityContextCurrentAccount implements CurrentAccount {

	@Override
	public Optional<UUID> userId() {
		var authentication = SecurityContextHolder.getContextHolderStrategy().getContext().getAuthentication();
		if (authentication != null && authentication.isAuthenticated()
				&& authentication.getPrincipal() instanceof AccountPrincipal principal) {
			return Optional.of(principal.userId());
		}
		return Optional.empty();
	}
}
