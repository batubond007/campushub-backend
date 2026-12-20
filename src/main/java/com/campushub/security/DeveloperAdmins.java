package com.campushub.security;

import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.campushub.config.CampushubProperties;
import com.campushub.model.AccountStatus;
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.repository.UserRepository;
import com.campushub.util.Emails;

/**
 * COD-133: the Developer Admins, the team members whose e-mail is in {@code APP_DEVELOPER_ADMIN_EMAILS}
 * ({@code campushub.developer-admin-emails}). The list is read once at start-up, so a change needs a restart.
 * <p>
 * The role is never stored in {@code users.role}: it is worked out from the list every time an access token is
 * issued (log-in, refresh), so nothing in the application can give it or take it away, and an address removed
 * from the list loses it with the next token. A Developer Admin's stored role stays what it was.
 */
@Component
public class DeveloperAdmins {

	private final Set<String> emails;

	private final UserRepository users;

	public DeveloperAdmins(CampushubProperties properties, UserRepository users) {
		this.emails = properties.developerAdminEmails()
			.stream()
			.filter((email) -> email != null && !email.isBlank())
			.map(Emails::normalize)
			.collect(Collectors.toUnmodifiableSet());
		this.users = users;
	}

	/** True for an active (verified) account whose e-mail is in the list. */
	public boolean isDeveloperAdmin(User user) {
		return user.getStatus() == AccountStatus.ACTIVE && emails.contains(Emails.normalize(user.getEmail()));
	}

	/** Same, by user id, for checks that read the user from the database instead of the access token. */
	public boolean isDeveloperAdmin(long userId) {
		return users.findById(userId).map(this::isDeveloperAdmin).orElse(false);
	}

	/** The role the user acts with: DEVELOPER_ADMIN for the listed addresses, otherwise their stored role. */
	public Role roleOf(User user) {
		return isDeveloperAdmin(user) ? Role.DEVELOPER_ADMIN : user.getRole();
	}

}
