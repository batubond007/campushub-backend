package com.campushub.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * COD-16: body of {@code POST /api/clubs/{id}/announcements} and {@code PUT /api/clubs/{id}/announcements/{id}}
 * ({@code AnnouncementRequest} in the frontend). Blank lines in {@code body} separate paragraphs.
 */
public record AnnouncementRequest(
		@NotBlank(message = "Title is required.")
		@Size(max = 120, message = "Title can be at most 120 characters.") String title,
		@NotBlank(message = "Text is required.")
		@Size(max = 2000, message = "Text can be at most 2000 characters.") String body) {
}
