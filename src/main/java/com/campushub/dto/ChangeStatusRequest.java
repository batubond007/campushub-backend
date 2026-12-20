package com.campushub.dto;

import jakarta.validation.constraints.NotNull;

import com.campushub.model.AccountStatus;

/**
 * {@code PUT /api/users/{id}/status} body ({@code ChangeStatusRequest} in the frontend): DISABLED disables the account,
 * ACTIVE enables it again.
 */
public record ChangeStatusRequest(@NotNull(message = "Status is required.") AccountStatus status) {
}
