package com.campushub.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * COD-23 (US-15): {@code POST /api/listings} body ({@code CreateListingRequest} in the frontend). Type, title and
 * description are required (AC-01). {@code type} is SECOND_HAND, LOST or FOUND; it is a string here so that a wrong
 * value gets a field error like the other fields.
 */
public record CreateListingRequest(
		@NotNull(message = "Type is required.")
		@Pattern(regexp = "SECOND_HAND|LOST|FOUND", message = "Type must be second-hand, lost or found.") String type,
		@NotBlank(message = "Title is required.")
		@Size(max = 100, message = "Title can be at most 100 characters.") String title,
		@NotBlank(message = "Description is required.")
		@Size(max = 1000, message = "Description can be at most 1000 characters.") String description) {
}
