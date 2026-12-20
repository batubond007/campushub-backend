package com.campushub.dto;

import java.time.Instant;

import com.campushub.model.ClubAnnouncement;

/**
 * COD-16: an announcement on a club's page ({@code Announcement} in the frontend). {@code updatedAt} is
 * {@code null} until the Club Manager edits it.
 */
public record Announcement(Long id, Long clubId, String title, String body, Instant createdAt, Instant updatedAt) {

	public static Announcement of(ClubAnnouncement announcement) {
		return new Announcement(announcement.getId(), announcement.getClubId(), announcement.getTitle(),
				announcement.getBody(), announcement.getCreatedAt(), announcement.getUpdatedAt());
	}

}
