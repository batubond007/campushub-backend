package com.campushub.service;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campushub.dto.PageResponse;
import com.campushub.dto.UserAccount;
import com.campushub.exception.ApiException;
import com.campushub.exception.ErrorCode;
import com.campushub.exception.Problems;
import com.campushub.model.AccountStatus;
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.repository.RefreshTokenRepository;
import com.campushub.repository.UserRepository;
import com.campushub.security.DeveloperAdmins;

/**
 * COD-13 / US-05: a System Admin (and a Developer Admin, COD-133) finds users, changes their role and disables or
 * enables their account. Product Owner decisions (20.12.2026):
 * <ul>
 * <li>Only STUDENT, UNIVERSITY_ADMIN and SYSTEM_ADMIN can be given here. CLUB_MANAGER stays tied to a club: it is
 * given and taken on the club pages (COD-119), so a Club Manager's role is not changed here either.
 * DEVELOPER_ADMIN only comes from the server configuration (COD-133).</li>
 * <li>Nobody changes their own account, so there is always someone left who can manage users.</li>
 * <li>Developer Admin accounts are not changed here: their role comes from the configuration.</li>
 * <li>A disabled account can be enabled again.</li>
 * </ul>
 * Accounts that have not verified their e-mail are left alone: enabling one would skip the verification.
 * A new role shows in the user's next access token (at the latest after 15 minutes or on their next log-in).
 * Disabling ends every session of the user: they can no longer log in or refresh, and their current access token
 * stops working within 15 minutes.
 */
@Service
public class UserManagementService {

	/** The roles a System Admin can give. */
	static final Set<Role> ASSIGNABLE_ROLES = EnumSet.of(Role.STUDENT, Role.UNIVERSITY_ADMIN, Role.SYSTEM_ADMIN);

	private static final Sort BY_NAME = Sort.by("fullName").ascending().and(Sort.by("id").ascending());

	private final UserRepository users;

	private final RefreshTokenRepository refreshTokens;

	private final DeveloperAdmins developerAdmins;

	public UserManagementService(UserRepository users, RefreshTokenRepository refreshTokens,
			DeveloperAdmins developerAdmins) {
		this.users = users;
		this.refreshTokens = refreshTokens;
		this.developerAdmins = developerAdmins;
	}

	/** Every account whose name or e-mail contains {@code text} (any letter case; empty = all), A to Z by name. */
	@Transactional(readOnly = true)
	@PreAuthorize("hasRole('SYSTEM_ADMIN')")
	public PageResponse<UserAccount> list(String text, int page, int size) {
		String needle = (text == null) ? "" : text.trim().toLowerCase(Locale.ROOT);
		return PageResponse.of(users.searchAll(needle, PageRequest.of(page, size, BY_NAME)), this::account);
	}

	/**
	 * Gives the user STUDENT, UNIVERSITY_ADMIN or SYSTEM_ADMIN.
	 *
	 * @throws ApiException NOT_FOUND, VALIDATION_FAILED with {@code fieldErrors.role} for CLUB_MANAGER and
	 * DEVELOPER_ADMIN, CANNOT_CHANGE_OWN_ACCOUNT, DEVELOPER_ADMIN_ACCOUNT, ACCOUNT_NOT_VERIFIED, USER_MANAGES_CLUB
	 */
	@Transactional
	@PreAuthorize("hasRole('SYSTEM_ADMIN')")
	public UserAccount changeRole(long adminId, long userId, Role role) {
		if (!ASSIGNABLE_ROLES.contains(role)) {
			throw new ApiException(ErrorCode.VALIDATION_FAILED, "Please check the highlighted fields.",
					Map.of("role", notAssignable(role)));
		}
		User user = changeable(adminId, userId);
		if (user.getRole() == Role.CLUB_MANAGER) {
			throw new ApiException(ErrorCode.USER_MANAGES_CLUB,
					"This user manages a club. A University Admin must give the club another Club Manager first.");
		}
		user.setRole(role);
		return account(user);
	}

	/**
	 * DISABLED: the user can no longer log in and every session of theirs ends. ACTIVE: enabled again (they log in
	 * anew; the old sessions stay ended).
	 *
	 * @throws ApiException NOT_FOUND, VALIDATION_FAILED with {@code fieldErrors.status} for PENDING_VERIFICATION,
	 * CANNOT_CHANGE_OWN_ACCOUNT, DEVELOPER_ADMIN_ACCOUNT, ACCOUNT_NOT_VERIFIED
	 */
	@Transactional
	@PreAuthorize("hasRole('SYSTEM_ADMIN')")
	public UserAccount changeStatus(long adminId, long userId, AccountStatus status) {
		if (status != AccountStatus.ACTIVE && status != AccountStatus.DISABLED) {
			throw new ApiException(ErrorCode.VALIDATION_FAILED, "Please check the highlighted fields.",
					Map.of("status", "Status must be ACTIVE or DISABLED."));
		}
		User user = changeable(adminId, userId);
		if (status == AccountStatus.DISABLED && user.getStatus() != AccountStatus.DISABLED) {
			refreshTokens.deleteAllByUserId(user.getId());
		}
		user.setStatus(status);
		return account(user);
	}

	/** The account to change; refused for the admin's own account, Developer Admins and unverified accounts. */
	private User changeable(long adminId, long userId) {
		User user = users.findById(userId).orElseThrow(UserManagementService::notFound);
		if (user.getId() == adminId) {
			throw new ApiException(ErrorCode.CANNOT_CHANGE_OWN_ACCOUNT,
					"You cannot change your own role or disable your own account.");
		}
		if (developerAdmins.isDeveloperAdmin(user)) {
			throw new ApiException(ErrorCode.DEVELOPER_ADMIN_ACCOUNT,
					"Developer Admin accounts are managed in the server configuration and cannot be changed here.");
		}
		if (user.getStatus() == AccountStatus.PENDING_VERIFICATION) {
			throw new ApiException(ErrorCode.ACCOUNT_NOT_VERIFIED, "This user has not verified their e-mail yet.");
		}
		return user;
	}

	private static String notAssignable(Role role) {
		if (role == Role.CLUB_MANAGER) {
			return "The Club Manager role is given on the club pages, when a University Admin assigns a club's manager.";
		}
		if (role == Role.DEVELOPER_ADMIN) {
			return "The Developer Admin role comes from the server configuration and cannot be given here.";
		}
		return "Role is required.";
	}

	private UserAccount account(User user) {
		return UserAccount.of(user, developerAdmins.isDeveloperAdmin(user));
	}

	public static ApiException notFound() {
		return Problems.notFound("This user could not be found.");
	}

}
