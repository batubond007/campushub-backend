package com.campushub.dto;

import java.time.Instant;

import com.campushub.model.Event;

/**
 * One event with everything the detail page shows ({@code EventDetail} in the frontend: {@code CampusEvent}
 * plus {@code ended}, {@code editable} and {@code participantCount}). {@code editable} (COD-136) is false from
 * 24 hours before the start.
 */
public record EventDetail(Long id, String title, String description, String location, Instant startTime,
		Instant endTime, String organizerName, boolean official, Instant createdAt, boolean attending,
		boolean ended, boolean editable, long participantCount) {

	public static EventDetail of(Event event, Instant now, boolean attending, long participantCount) {
		return new EventDetail(event.getId(), event.getTitle(), event.getDescription(), event.getLocation(),
				event.getStartTime(), event.getEndTime(), event.getOrganizerName(), event.isOfficial(),
				event.getCreatedAt(), attending, event.hasEnded(now), event.canBeEdited(now), participantCount);
	}

}
