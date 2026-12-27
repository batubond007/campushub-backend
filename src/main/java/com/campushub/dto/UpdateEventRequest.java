package com.campushub.dto;

import java.time.Instant;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * {@code PUT /api/events/{id}} body ({@code UpdateEventRequest} in the frontend): the fields of
 * {@link CreateEventRequest} plus, for a club event, an optional new {@code capacity} (COD-159). Without it the
 * quota stays as it is; an official campus event has no quota, so it is ignored there. COD-160: the optional
 * {@code contactEmail} is sent again like the other fields, so leaving it out or empty removes it.
 */
public record UpdateEventRequest(
		@NotBlank(message = "Title is required.")
		@Size(max = 120, message = "Title can be at most 120 characters.") String title,
		@NotBlank(message = "Description is required.")
		@Size(max = 2000, message = "Description can be at most 2000 characters.") String description,
		@NotBlank(message = "Location is required.")
		@Size(max = 200, message = "Location can be at most 200 characters.") String location,
		@NotNull(message = "Start time is required.") Instant startTime,
		@NotNull(message = "End time is required.") Instant endTime,
		@Min(value = 1, message = "Maximum number of participants must be at least 1.")
		@Max(value = CreateClubEventRequest.MAX_CAPACITY,
				message = "Maximum number of participants can be at most 10000.") Integer capacity,
		@Email(regexp = "^$|^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$", message = "Please enter a valid e-mail address.")
		@Size(max = 254, message = "Contact e-mail can be at most 254 characters.") String contactEmail) {
}
