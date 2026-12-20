package com.campushub.dto;

import jakarta.validation.constraints.NotNull;

import com.campushub.model.Role;

/**
 * {@code PUT /api/users/{id}/role} body ({@code ChangeRoleRequest} in the frontend): STUDENT, UNIVERSITY_ADMIN or
 * SYSTEM_ADMIN. CLUB_MANAGER is given on the club pages and DEVELOPER_ADMIN only by the server configuration.
 */
public record ChangeRoleRequest(@NotNull(message = "Role is required.") Role role) {
}
