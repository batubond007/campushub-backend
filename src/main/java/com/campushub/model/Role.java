package com.campushub.model;

/** Same values as {@code Role} in the frontend's {@code src/features/auth/types.ts}. */
public enum Role {

	STUDENT, CLUB_MANAGER, UNIVERSITY_ADMIN, SYSTEM_ADMIN,

	/**
	 * COD-133: the development team; can do everything the other roles can (see SecurityConfig#roleHierarchy).
	 * Never stored in {@code users.role}: it comes from {@code APP_DEVELOPER_ADMIN_EMAILS} when a token is issued
	 * (see {@link com.campushub.security.DeveloperAdmins}), so it cannot be given or removed in the application.
	 */
	DEVELOPER_ADMIN

}
