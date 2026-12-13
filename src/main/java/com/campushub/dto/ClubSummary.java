package com.campushub.dto;

import java.time.Instant;

import com.campushub.model.Club;

/** A club in the list and the answer to create ({@code Club} in the frontend's {@code src/features/clubs/types.ts}). */
public record ClubSummary(Long id, String name, String description, String managerName, Instant createdAt) {

	public static ClubSummary of(Club club) {
		return new ClubSummary(club.getId(), club.getName(), club.getDescription(), club.getManager().getFullName(),
				club.getCreatedAt());
	}

}
