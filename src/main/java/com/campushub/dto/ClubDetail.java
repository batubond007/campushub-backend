package com.campushub.dto;

import java.time.Instant;

import com.campushub.model.Club;

/**
 * COD-18: one club's page ({@code ClubDetail} in the frontend: {@code Club} plus {@code memberCount} and
 * {@code member}). {@code member} is true when the signed-in user has joined the club, so the page shows
 * "Leave club" instead of "Join club".
 */
public record ClubDetail(Long id, String name, String description, String managerName, Instant createdAt,
		long memberCount, boolean member) {

	public static ClubDetail of(Club club, long memberCount, boolean member) {
		return new ClubDetail(club.getId(), club.getName(), club.getDescription(), club.getManager().getFullName(),
				club.getCreatedAt(), memberCount, member);
	}

}
