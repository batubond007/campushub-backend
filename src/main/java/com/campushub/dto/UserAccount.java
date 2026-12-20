package com.campushub.dto;

import java.time.Instant;

import com.campushub.model.AccountStatus;
import com.campushub.model.Role;
import com.campushub.model.User;

/**
 * COD-13 (US-05): one account in user and role management ({@code UserAccount} in the frontend).
 * {@code role} is the stored role; {@code developerAdmin} is true for the verified accounts in
 * APP_DEVELOPER_ADMIN_EMAILS (COD-133), which cannot be changed there.
 */
public record UserAccount(Long id, String fullName, String email, Role role, AccountStatus status,
		boolean developerAdmin, Instant createdAt) {

	public static UserAccount of(User user, boolean developerAdmin) {
		return new UserAccount(user.getId(), user.getFullName(), user.getEmail(), user.getRole(), user.getStatus(),
				developerAdmin, user.getCreatedAt());
	}

}
