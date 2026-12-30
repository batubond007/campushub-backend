package com.campushub.dto;

import java.time.Instant;

import com.campushub.model.Event;

/**
 * One event with everything the detail page shows ({@code EventDetail} in the frontend: {@code CampusEvent}
 * plus {@code ended}, {@code editable}, {@code joinable} and {@code participantCount}). {@code editable} (COD-136)
 * is false from 24 hours before the start, {@code joinable} (COD-15) from 12 hours before the start. COD-17:
 * {@code clubId} is the organising club ({@code null} for an official campus event), {@code capacity} the maximum
 * number of participants and {@code placesLeft} how many can still join (both {@code null} when there is no limit).
 * COD-160: {@code contactEmail} is how to reach the organizer ({@code null} when none was given).
 */
public record EventDetail(Long id, String title, String description, String location, Instant startTime,
		Instant endTime, String organizerName, boolean official, Instant createdAt, boolean attending,
		boolean ended, boolean editable, boolean joinable, long participantCount, Long clubId, Integer capacity,
		Integer placesLeft, String contactEmail) {

	public static EventDetail of(Event event, Instant now, boolean attending, long participantCount) {
		return new EventDetail(event.getId(), event.getTitle(), event.getDescription(), event.getLocation(),
				event.getStartTime(), event.getEndTime(), event.getOrganizerName(), event.isOfficial(),
				event.getCreatedAt(), attending, event.hasEnded(now), event.canBeEdited(now),
				event.canBeJoined(now), participantCount, event.getClubId(), event.getCapacity(),
				event.placesLeft(participantCount), event.getContactEmail());
	}

}
