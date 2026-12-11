package com.campushub.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * {@code POST /api/clubs} body ({@code CreateClubRequest} in the frontend). {@code managerEmail} is the METU e-mail
 * of the registered student who becomes the Club Manager.
 */
public record CreateClubRequest(
		@NotBlank(message = "Club name is required.")
		@Size(max = 100, message = "Club name can be at most 100 characters.") String name,
		@NotBlank(message = "Description is required.")
		@Size(max = 1000, message = "Description can be at most 1000 characters.") String description,
		@NotBlank(message = "Club Manager's e-mail is required.")
		@Size(max = 254, message = "E-mail can be at most 254 characters.") String managerEmail) {
}
