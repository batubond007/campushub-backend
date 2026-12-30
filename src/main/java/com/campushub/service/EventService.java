package com.campushub.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campushub.dto.CampusEvent;
import com.campushub.dto.CreateClubEventRequest;
import com.campushub.dto.CreateEventRequest;
import com.campushub.dto.EventDetail;
import com.campushub.dto.PageResponse;
import com.campushub.dto.UpdateEventRequest;
import com.campushub.exception.ApiException;
import com.campushub.exception.ErrorCode;
import com.campushub.exception.Problems;
import com.campushub.model.Club;
import com.campushub.model.Event;
import com.campushub.model.EventParticipant;
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.repository.ClubRepository;
import com.campushub.repository.EventParticipantRepository;
import com.campushub.repository.EventRepository;
import com.campushub.repository.UserRepository;
import com.campushub.security.DeveloperAdmins;

@Service
public class EventService {

	private static final Sort SOONEST_FIRST = Sort.by("startTime").ascending().and(Sort.by("id").ascending());

	/** COD-15: the events page also shows events that ended this recently. */
	public static final Duration PAST_EVENTS_WINDOW = Duration.ofDays(5);

	private static final String START_IN_FUTURE = "Start time must be in the future.";

	private static final String NEW_START_TOO_SOON = "A new start time must be at least 24 hours away.";

	private final EventRepository events;

	private final EventParticipantRepository participants;

	private final UserRepository users;

	private final Clock clock;

	private final ClubRepository clubs;

	private final DeveloperAdmins developerAdmins;

	public EventService(EventRepository events, EventParticipantRepository participants, UserRepository users,
			Clock clock, ClubRepository clubs, DeveloperAdmins developerAdmins) {
		this.events = events;
		this.participants = participants;
		this.users = users;
		this.clock = clock;
		this.clubs = clubs;
		this.developerAdmins = developerAdmins;
	}

	/**
	 * Upcoming events (not ended yet), soonest first, each marked {@code attending} when this user has joined it.
	 * A page past the end has no content (not an error).
	 */
	@Transactional(readOnly = true)
	public PageResponse<CampusEvent> upcoming(long userId, int page, int size) {
		var result = events.findByEndTimeAfter(clock.instant(), PageRequest.of(page, size, SOONEST_FIRST));
		List<Long> ids = result.getContent().stream().map(Event::getId).toList();
		Set<Long> joined = ids.isEmpty() ? Set.of() : participants.joinedAmong(userId, ids);
		return PageResponse.of(result, (event) -> CampusEvent.of(event, joined.contains(event.getId())));
	}

	/**
	 * COD-15: events that ended in the last 5 days ({@link #PAST_EVENTS_WINDOW}), newest first, each marked
	 * {@code attending} when this user had joined it.
	 */
	@Transactional(readOnly = true)
	public List<CampusEvent> recentlyEnded(long userId) {
		Instant now = clock.instant();
		List<Event> ended = events
			.findByEndTimeGreaterThanAndEndTimeLessThanEqualOrderByStartTimeDescIdDesc(now.minus(PAST_EVENTS_WINDOW), now);
		List<Long> ids = ended.stream().map(Event::getId).toList();
		Set<Long> joined = ids.isEmpty() ? Set.of() : participants.joinedAmong(userId, ids);
		return ended.stream().map((event) -> CampusEvent.of(event, joined.contains(event.getId()))).toList();
	}

	/** COD-15 / AC-06 "I'm Attending": the events this user has joined that have not ended yet, soonest first. */
	@Transactional(readOnly = true)
	public List<CampusEvent> attending(long userId) {
		return participants.upcomingJoinedBy(userId, clock.instant())
			.stream()
			.map((event) -> CampusEvent.of(event, true))
			.toList();
	}

	/**
	 * US-06: one event, also after it has ended ({@code ended = true}), so old links still open.
	 *
	 * @throws ApiException NOT_FOUND when there is no such event
	 */
	@Transactional(readOnly = true)
	public EventDetail detail(long userId, long id) {
		return detailOf(events.findById(id).orElseThrow(EventService::notFound), userId, clock.instant());
	}

	public static ApiException notFound() {
		return Problems.notFound("This event could not be found. It may have been removed.");
	}

	/**
	 * COD-15 / US-07: a student joins an event. Students and Club Managers may join; the role is also checked by
	 * {@code @PreAuthorize}, so University Admins get 403.
	 *
	 * @throws ApiException NOT_FOUND when there is no such event, EVENT_ENDED (409) when it is already over (AC-05),
	 * EVENT_JOIN_CLOSED (409) from 12 hours before the start ({@link Event#JOIN_CUTOFF}), ALREADY_JOINED (409) when
	 * this student has already joined it (AC-03), EVENT_FULL (409) when a club event's quota is reached (COD-17 AC-05)
	 */
	@Transactional
	@PreAuthorize("hasAnyRole('STUDENT', 'CLUB_MANAGER')")
	public EventDetail join(long userId, long id) {
		Instant now = clock.instant();
		// Locked: the quota check below and the insert happen as one step, also for two students at once.
		Event event = events.findByIdForUpdate(id).orElseThrow(EventService::notFound);
		if (event.hasEnded(now)) {
			throw new ApiException(ErrorCode.EVENT_ENDED, "This event has already ended and can no longer be joined.");
		}
		if (participants.existsByEventIdAndUserId(id, userId)) {
			throw alreadyJoined();
		}
		if (!event.canBeJoined(now)) {
			throw new ApiException(ErrorCode.EVENT_JOIN_CLOSED,
					"Joining closes 12 hours before the event starts, so this event can no longer be joined.");
		}
		Integer placesLeft = event.placesLeft(participants.countByEventId(id));
		if (placesLeft != null && placesLeft == 0) {
			throw new ApiException(ErrorCode.EVENT_FULL, "This event is full. No places are left.");
		}
		try {
			participants.saveAndFlush(new EventParticipant(id, userId, now));
		}
		catch (DataIntegrityViolationException ex) {
			// Two clicks at the same moment: the unique key lets only one of them in.
			throw alreadyJoined();
		}
		return detailOf(event, userId, now);
	}

	/**
	 * COD-15 / AC-04: a student cancels their participation. Cancelling when not joined changes nothing (so a
	 * repeated click is harmless). An event that is already over keeps its participants.
	 *
	 * @throws ApiException NOT_FOUND when there is no such event, EVENT_ENDED (409) when it is already over
	 */
	@Transactional
	@PreAuthorize("hasAnyRole('STUDENT', 'CLUB_MANAGER')")
	public EventDetail cancelParticipation(long userId, long id) {
		Instant now = clock.instant();
		Event event = events.findById(id).orElseThrow(EventService::notFound);
		if (event.hasEnded(now)) {
			throw new ApiException(ErrorCode.EVENT_ENDED,
					"This event has already ended, so your participation can no longer be cancelled.");
		}
		participants.deleteByEventIdAndUserId(id, userId);
		return detailOf(event, userId, now);
	}

	private static ApiException alreadyJoined() {
		return new ApiException(ErrorCode.ALREADY_JOINED, "You have already joined this event.");
	}

	private EventDetail detailOf(Event event, long userId, Instant now) {
		return EventDetail.of(event, now, participants.existsByEventIdAndUserId(event.getId(), userId),
				participants.countByEventId(event.getId()));
	}

	/**
	 * COD-118: a University Admin creates an official event. The role is also checked per URL in SecurityConfig,
	 * so other roles get 403 before their body is even validated (same order as the frontend mock).
	 */
	@Transactional
	@PreAuthorize("hasRole('UNIVERSITY_ADMIN')")
	public CampusEvent create(long userId, CreateEventRequest request) {
		Instant now = clock.instant();
		checkTimes(request.startTime(), request.endTime(), now, START_IN_FUTURE);

		User organizer = users.findById(userId).orElseThrow(Problems::unauthenticated);
		Event event = new Event(request.title().trim(), request.description().trim(), request.location().trim(),
				request.startTime(), request.endTime(), organizer.getFullName(), true, organizer.getId(), now);
		event.changeContactEmail(contactEmail(request.contactEmail()));
		return CampusEvent.of(events.save(event), false);
	}

	/**
	 * COD-17 / US-09: a Club Manager creates an event for their own club with a participation quota. The club is
	 * the organizer (not an official campus event). CLUB_MANAGER is also checked per URL in SecurityConfig;
	 * here the club must be theirs (a Developer Admin may use every club, COD-133).
	 *
	 * @throws ApiException NOT_FOUND when there is no such club, FORBIDDEN (AC-01) when the user does not manage
	 * it, VALIDATION_FAILED for invalid times (the other fields use Bean Validation, AC-02 and AC-03)
	 */
	@Transactional
	@PreAuthorize("hasRole('CLUB_MANAGER')")
	public EventDetail createForClub(long userId, long clubId, CreateClubEventRequest request) {
		Instant now = clock.instant();
		Club club = clubs.findById(clubId).orElseThrow(ClubService::notFound);
		if (!club.isManagedBy(userId) && !developerAdmins.isDeveloperAdmin(userId)) {
			throw Problems.forbidden();
		}
		checkTimes(request.startTime(), request.endTime(), now, START_IN_FUTURE);

		Event event = Event.forClub(club, request.title().trim(), request.description().trim(),
				request.location().trim(), request.startTime(), request.endTime(), request.capacity(), userId, now);
		event.changeContactEmail(contactEmail(request.contactEmail()));
		return detailOf(events.save(event), userId, now);
	}

	/**
	 * COD-129 / US-24: a University Admin edits an event. All fields are sent again and follow the same rules as
	 * {@link #create}; the organizer stays the original one. COD-136: editing closes 24 hours before the event
	 * starts ({@link Event#EDIT_CUTOFF}), so participants do not see a new time or place at the last minute. COD-153:
	 * for the same reason, a new start time must also be at least 24 hours away (Sprint 2 review finding 2).
	 * COD-159 / US-28: a Club Manager edits their own club's events with the same rules, and may change a club
	 * event's quota, but never below the number of students who have already joined (AC-03).
	 *
	 * @throws ApiException NOT_FOUND when there is no such event, FORBIDDEN when a Club Manager does not manage
	 * the event's club (AC-04), EVENT_ENDED (409) when it is already over, EVENT_EDIT_CLOSED (409) from 24 hours
	 * before the start, VALIDATION_FAILED for invalid times or a quota below the participants
	 */
	@Transactional
	@PreAuthorize("hasAnyRole('UNIVERSITY_ADMIN', 'CLUB_MANAGER')")
	public EventDetail update(long userId, long id, UpdateEventRequest request) {
		Instant now = clock.instant();
		// Locked like join: the quota check below and a join at the same moment cannot both pass.
		Event event = events.findByIdForUpdate(id).orElseThrow(EventService::notFound);
		checkCanManage(userId, event);
		if (event.hasEnded(now)) {
			throw new ApiException(ErrorCode.EVENT_ENDED, "This event has already ended and can no longer be edited.");
		}
		if (!event.canBeEdited(now)) {
			throw new ApiException(ErrorCode.EVENT_EDIT_CLOSED,
					"This event starts in less than 24 hours and can no longer be edited.");
		}
		// A new start time must be at least 24 hours away, so an event cannot be moved into the time when it can no
		// longer be edited; an unchanged one already is (checked above).
		boolean startChanged = !request.startTime().equals(event.getStartTime());
		checkTimes(request.startTime(), request.endTime(), startChanged ? now.plus(Event.EDIT_CUTOFF) : null,
				NEW_START_TOO_SOON);
		// Only a club event has a quota; an official campus event stays without a limit.
		Integer capacity = (event.getClubId() == null) ? null : request.capacity();
		if (capacity != null) {
			long joined = participants.countByEventId(id);
			if (capacity < joined) {
				throw new ApiException(ErrorCode.VALIDATION_FAILED, "Please check the highlighted fields.",
						Map.of("capacity", "The maximum number of participants cannot be lower than the number who "
								+ "have already joined (" + joined + ")."));
			}
		}

		event.update(request.title().trim(), request.description().trim(), request.location().trim(),
				request.startTime(), request.endTime());
		event.changeContactEmail(contactEmail(request.contactEmail()));
		if (capacity != null) {
			event.changeCapacity(capacity);
		}
		return detailOf(events.save(event), userId, now);
	}

	/**
	 * COD-129 / US-24: a University Admin deletes an event; it no longer appears in the list or opens. Its
	 * participations go with it (ON DELETE CASCADE in V6). COD-159 / US-28: a Club Manager deletes their own club's
	 * events; deleting is how an event is cancelled, so it has no time limit (COD-136).
	 *
	 * @throws ApiException NOT_FOUND when there is no such event, FORBIDDEN when a Club Manager does not manage
	 * the event's club (AC-04)
	 */
	@Transactional
	@PreAuthorize("hasAnyRole('UNIVERSITY_ADMIN', 'CLUB_MANAGER')")
	public void delete(long userId, long id) {
		Event event = events.findById(id).orElseThrow(EventService::notFound);
		checkCanManage(userId, event);
		events.delete(event);
	}

	/**
	 * COD-159: University Admins manage every event (a Developer Admin too, COD-133); a Club Manager only the events
	 * of the club they manage, so an official campus event or another club's event gets 403 (AC-04).
	 */
	private void checkCanManage(long userId, Event event) {
		if (developerAdmins.isDeveloperAdmin(userId)) {
			return;
		}
		User user = users.findById(userId).orElseThrow(Problems::unauthenticated);
		if (user.getRole() == Role.UNIVERSITY_ADMIN) {
			return;
		}
		boolean managesItsClub = event.getClubId() != null
				&& clubs.findById(event.getClubId()).map((club) -> club.isManagedBy(userId)).orElse(false);
		if (!managesItsClub) {
			throw Problems.forbidden();
		}
	}

	/** COD-160: the contact e-mail as stored: trimmed, or {@code null} when it was left out or blank. */
	private static String contactEmail(String value) {
		return (value == null || value.isBlank()) ? null : value.trim();
	}

	/**
	 * The rules for start and end time, shared by create and edit (the other fields use Bean Validation). The start
	 * must come after {@code earliestStart}, or {@code startMessage} is shown; {@code null} skips that check.
	 */
	private static void checkTimes(Instant startTime, Instant endTime, Instant earliestStart, String startMessage) {
		Map<String, String> errors = new LinkedHashMap<>();
		if (earliestStart != null && !startTime.isAfter(earliestStart)) {
			errors.put("startTime", startMessage);
		}
		if (!endTime.isAfter(startTime)) {
			errors.put("endTime", "End time must be after the start time.");
		}
		if (!errors.isEmpty()) {
			throw new ApiException(ErrorCode.VALIDATION_FAILED, "Please check the highlighted fields.", errors);
		}
	}

}
