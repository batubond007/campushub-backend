package com.campushub.dto;

import com.campushub.model.User;

/** A student who can be assigned as a Club Manager ({@code ManagerCandidate} in the frontend). */
public record ManagerCandidate(Long id, String fullName, String email) {

	public static ManagerCandidate of(User user) {
		return new ManagerCandidate(user.getId(), user.getFullName(), user.getEmail());
	}

}
