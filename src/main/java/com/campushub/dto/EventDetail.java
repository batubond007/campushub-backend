package com.campushub.dto;

import java.time.Instant;

import com.campushub.model.Event;

/**
 * One event with everything the detail page shows ({@code EventDetail} in the frontend: {@code CampusEvent}
 * plus {@code ended}, {@code editable} and {@code participantCount}). {@code editable} (COD-136) is false from
 * 24 hours before the start. COD-17: {@code clubId} is the organising club ({@code null} for an official campus
 * event), {@code capacity} the maximum number of participants and {@code placesLeft} how many can still join
 * (both {@code null} when there is no limit).
 */
public record EventDetail(Long id, String title, String description, String location, Instant startTime,
		Instant endTime, String organizerName, boolean official, Instant createdAt, boolean attending,
		boolean ended, boolean editable, long participantCount, Long clubId, Integer capacity, Integer placesLeft) {

	public static EventDetail of(Event event, Instant now, boolean attending, long participantCount) {
		return new EventDetail(event.getId(), event.getTitle(), event.getDescription(), event.getLocation(),
				event.getStartTime(), event.getEndTime(), event.getOrganizerName(), event.isOfficial(),
				event.getCreatedAt(), attending, event.hasEnded(now), event.canBeEdited(now), participantCount,
				event.getClubId(), event.getCapacity(), event.placesLeft(participantCount));
	}

}
