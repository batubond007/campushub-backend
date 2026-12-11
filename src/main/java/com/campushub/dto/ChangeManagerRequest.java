package com.campushub.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * {@code PUT /api/clubs/{id}/manager} body ({@code ChangeManagerRequest} in the frontend): the METU e-mail of the
 * registered student who becomes the club's new Club Manager.
 */
public record ChangeManagerRequest(
		@NotBlank(message = "Club Manager's e-mail is required.")
		@Size(max = 254, message = "E-mail can be at most 254 characters.") String managerEmail) {
}
