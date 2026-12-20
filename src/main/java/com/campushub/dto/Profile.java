package com.campushub.dto;

import java.time.Instant;
import java.util.List;

import com.campushub.model.AccountStatus;
import com.campushub.model.Role;
import com.campushub.model.User;

/** The user as the frontend sees it ({@code Profile} in {@code src/features/auth/types.ts}). Never contains the password hash. */
public record Profile(Long id, String email, String fullName, String department, String bio, List<String> interests,
		Role role, AccountStatus status, Instant createdAt) {

	/** @param role the role the user acts with (COD-133: DEVELOPER_ADMIN is not the stored role, see DeveloperAdmins) */
	public static Profile of(User user, Role role) {
		// Interests have no storage yet (no screen edits them); the field is already part of the contract.
		return new Profile(user.getId(), user.getEmail(), user.getFullName(), user.getDepartment(), user.getBio(),
				List.of(), role, user.getStatus(), user.getCreatedAt());
	}

}
