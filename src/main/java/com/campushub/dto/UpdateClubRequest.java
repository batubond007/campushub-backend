package com.campushub.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * {@code PUT /api/clubs/{id}} body ({@code UpdateClubRequest} in the frontend): the club's details. The Club Manager
 * is changed separately ({@code PUT /api/clubs/{id}/manager}).
 */
public record UpdateClubRequest(
		@NotBlank(message = "Club name is required.")
		@Size(max = 100, message = "Club name can be at most 100 characters.") String name,
		@NotBlank(message = "Description is required.")
		@Size(max = 1000, message = "Description can be at most 1000 characters.") String description) {
}
