package com.campushub.dto;

import java.util.List;

import com.campushub.model.AccountStatus;
import com.campushub.model.Role;
import com.campushub.model.User;

/** Test tools: one account, with the clubs it manages (an account that manages a club is not deleted). */
public record TestAccount(Long id, String email, String fullName, Role role, AccountStatus status,
		List<String> managedClubs) {

	public static TestAccount of(User user, List<String> managedClubs) {
		return new TestAccount(user.getId(), user.getEmail(), user.getFullName(), user.getRole(), user.getStatus(),
				managedClubs);
	}

}
