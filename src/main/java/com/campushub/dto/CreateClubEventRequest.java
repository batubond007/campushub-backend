package com.campushub.dto;

import java.time.Instant;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * COD-17: {@code POST /api/clubs/{id}/events} body ({@code CreateClubEventRequest} in the frontend): the fields of
 * {@link CreateEventRequest} (AC-02: title, date, time and location are required) plus {@code capacity}, the
 * maximum number of participants (AC-03: at least 1). COD-160: {@code contactEmail} is optional.
 */
public record CreateClubEventRequest(
		@NotBlank(message = "Title is required.")
		@Size(max = 120, message = "Title can be at most 120 characters.") String title,
		@NotBlank(message = "Description is required.")
		@Size(max = 2000, message = "Description can be at most 2000 characters.") String description,
		@NotBlank(message = "Location is required.")
		@Size(max = 200, message = "Location can be at most 200 characters.") String location,
		@NotNull(message = "Start time is required.") Instant startTime,
		@NotNull(message = "End time is required.") Instant endTime,
		@NotNull(message = "Maximum number of participants is required.")
		@Min(value = 1, message = "Maximum number of participants must be at least 1.")
		@Max(value = CreateClubEventRequest.MAX_CAPACITY,
				message = "Maximum number of participants can be at most 10000.") Integer capacity,
		@Email(regexp = "^$|^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$", message = "Please enter a valid e-mail address.")
		@Size(max = 254, message = "Contact e-mail can be at most 254 characters.") String contactEmail) {

	public static final int MAX_CAPACITY = 10_000;

}
