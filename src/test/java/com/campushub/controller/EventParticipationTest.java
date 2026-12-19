package com.campushub.controller;

import static com.campushub.support.TestTokens.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import com.campushub.model.AccountStatus;
import com.campushub.model.Event;
import com.campushub.model.EventParticipant;
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.repository.EventParticipantRepository;
import com.campushub.repository.EventRepository;
import com.campushub.repository.UserRepository;
import com.campushub.service.AccessTokenService;

/** COD-15 / US-07: joining an event and cancelling participation. */
@SpringBootTest
@AutoConfigureMockMvc
class EventParticipationTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private EventRepository events;

	@Autowired
	private EventParticipantRepository participants;

	@Autowired
	private UserRepository users;

	@Autowired
	private AccessTokenService tokens;

	private User admin;

	private String studentToken;

	private User student;

	private String otherStudentToken;

	private String managerToken;

	private String adminToken;

	@BeforeEach
	void setUp() {
		participants.deleteAll();
		events.deleteAll();
		admin = user("join-admin@metu.edu.tr", "Admin", Role.UNIVERSITY_ADMIN);
		adminToken = token(admin);
		student = user("join-student@metu.edu.tr", "Ayşe", Role.STUDENT);
		studentToken = token(student);
		otherStudentToken = token(user("join-other@metu.edu.tr", "Mert", Role.STUDENT));
		managerToken = token(user("join-manager@metu.edu.tr", "Burak", Role.CLUB_MANAGER));
	}

	private User user(String email, String name, Role role) {
		return users.findByEmail(email)
			.orElseGet(() -> users.save(new User(email, "x", name, role, AccountStatus.ACTIVE, Instant.now())));
	}

	private String token(User user) {
		return bearer(tokens.issue(user).value());
	}

	private Event event(String title, int startsInHours, int endsInHours) {
		Instant now = Instant.now();
		return events.save(new Event(title, "About it.", "Library", now.plus(startsInHours, ChronoUnit.HOURS),
				now.plus(endsInHours, ChronoUnit.HOURS), "ODTÜ Library", true, admin.getId(), now));
	}

	private String participation(Event event) {
		return "/api/events/" + event.getId() + "/participation";
	}

	@Test
	void joiningSavesTheParticipationAndTheEventSaysSo() throws Exception {
		Event event = event("Workshop", 24, 26);
		mvc.perform(get("/api/events/" + event.getId()).header("Authorization", studentToken))
			.andExpect(jsonPath("$.attending").value(false))
			.andExpect(jsonPath("$.participantCount").value(0));

		mvc.perform(post(participation(event)).header("Authorization", studentToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(event.getId()))
			.andExpect(jsonPath("$.attending").value(true))
			.andExpect(jsonPath("$.participantCount").value(1));

		// Saved: it is still joined when the page is opened again, but only for this student.
		mvc.perform(get("/api/events/" + event.getId()).header("Authorization", studentToken))
			.andExpect(jsonPath("$.attending").value(true));
		mvc.perform(get("/api/events/" + event.getId()).header("Authorization", otherStudentToken))
			.andExpect(jsonPath("$.attending").value(false))
			.andExpect(jsonPath("$.participantCount").value(1));
	}

	@Test
	void theSameEventCannotBeJoinedTwice() throws Exception {
		Event event = event("Workshop", 24, 26);
		mvc.perform(post(participation(event)).header("Authorization", studentToken)).andExpect(status().isOk());
		mvc.perform(post(participation(event)).header("Authorization", studentToken))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ALREADY_JOINED"))
			.andExpect(jsonPath("$.detail").value("You have already joined this event."));
		mvc.perform(get("/api/events/" + event.getId()).header("Authorization", studentToken))
			.andExpect(jsonPath("$.participantCount").value(1));
	}

	@Test
	void participationCanBeCancelledAndJoinedAgain() throws Exception {
		Event event = event("Workshop", 24, 26);
		mvc.perform(post(participation(event)).header("Authorization", studentToken)).andExpect(status().isOk());

		mvc.perform(delete(participation(event)).header("Authorization", studentToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.attending").value(false))
			.andExpect(jsonPath("$.participantCount").value(0));
		// A second cancel (e.g. a double click) changes nothing and is not an error.
		mvc.perform(delete(participation(event)).header("Authorization", studentToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.attending").value(false));

		mvc.perform(post(participation(event)).header("Authorization", studentToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.attending").value(true));
	}

	@Test
	void anEndedEventCannotBeJoinedOrLeft() throws Exception {
		Event ended = event("Orientation Day", -10, -2);
		mvc.perform(post(participation(ended)).header("Authorization", studentToken))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("EVENT_ENDED"))
			.andExpect(jsonPath("$.detail").value("This event has already ended and can no longer be joined."));
		mvc.perform(delete(participation(ended)).header("Authorization", studentToken))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("EVENT_ENDED"));
	}

	@Test
	void joiningClosesTwelveHoursBeforeTheStart() throws Exception {
		Event open = event("Career Fair", 13, 15);
		mvc.perform(get("/api/events/" + open.getId()).header("Authorization", studentToken))
			.andExpect(jsonPath("$.joinable").value(true));
		mvc.perform(post(participation(open)).header("Authorization", studentToken)).andExpect(status().isOk());

		for (Event closed : new Event[] { event("Workshop", 11, 13), event("Hackathon", -2, 20) }) {
			mvc.perform(get("/api/events/" + closed.getId()).header("Authorization", studentToken))
				.andExpect(jsonPath("$.joinable").value(false))
				.andExpect(jsonPath("$.ended").value(false));
			mvc.perform(post(participation(closed)).header("Authorization", studentToken))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("EVENT_JOIN_CLOSED"))
				.andExpect(jsonPath("$.detail")
					.value("Joining closes 12 hours before the event starts, so this event can no longer be joined."));
		}
	}

	@Test
	void participationCanStillBeCancelledInTheLastTwelveHours() throws Exception {
		Event event = event("Workshop", 11, 13);
		participants.save(new EventParticipant(event.getId(), student.getId(), Instant.now()));
		mvc.perform(post(participation(event)).header("Authorization", studentToken))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ALREADY_JOINED"));
		mvc.perform(delete(participation(event)).header("Authorization", studentToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.attending").value(false));
	}

	@Test
	void pastListsEventsThatEndedInTheLastFiveDaysNewestFirst() throws Exception {
		Event yesterday = event("Yesterday's Talk", -26, -24);
		event("Last Week's Fair", -24 * 7, -24 * 7 + 3);
		event("Tomorrow's Workshop", 24, 26);
		Event fourDaysAgo = event("Orientation Day", -24 * 4 - 3, -24 * 4);
		participants.save(new EventParticipant(fourDaysAgo.getId(), student.getId(), Instant.now()));

		mvc.perform(get("/api/events/past").header("Authorization", studentToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(2)))
			.andExpect(jsonPath("$[0].id").value(yesterday.getId()))
			.andExpect(jsonPath("$[0].attending").value(false))
			.andExpect(jsonPath("$[1].title").value("Orientation Day"))
			.andExpect(jsonPath("$[1].attending").value(true));
		mvc.perform(get("/api/events/past")).andExpect(status().isUnauthorized());
	}

	@Test
	void clubManagersMayJoinButUniversityAdminsMayNot() throws Exception {
		Event event = event("Workshop", 24, 26);
		mvc.perform(post(participation(event)).header("Authorization", managerToken)).andExpect(status().isOk());
		mvc.perform(post(participation(event)).header("Authorization", adminToken))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

	@Test
	void unknownEventIsNotFoundAndSigningInIsNeeded() throws Exception {
		mvc.perform(post("/api/events/999999/participation").header("Authorization", studentToken))
			.andExpect(status().isNotFound());
		mvc.perform(post("/api/events/abc/participation").header("Authorization", studentToken))
			.andExpect(status().isNotFound());
		mvc.perform(post("/api/events/1/participation")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/events/attending")).andExpect(status().isUnauthorized());
	}

	@Test
	void theListMarksJoinedEventsAndAttendingListsOnlyUpcomingOnes() throws Exception {
		Event later = event("Career Fair", 48, 50);
		Event sooner = event("Workshop", 24, 26);
		event("Concert", 30, 32);
		mvc.perform(post(participation(later)).header("Authorization", studentToken)).andExpect(status().isOk());
		mvc.perform(post(participation(sooner)).header("Authorization", studentToken)).andExpect(status().isOk());

		// An event the student joined that has since ended does not show under "I'm Attending".
		Event wasJoined = event("Past Talk", -10, -2);
		participants.save(new EventParticipant(wasJoined.getId(), student.getId(), Instant.now()));

		mvc.perform(get("/api/events/attending").header("Authorization", studentToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(2)))
			.andExpect(jsonPath("$[0].title").value("Workshop"))
			.andExpect(jsonPath("$[0].attending").value(true))
			.andExpect(jsonPath("$[1].title").value("Career Fair"));
		mvc.perform(get("/api/events/attending").header("Authorization", otherStudentToken))
			.andExpect(jsonPath("$", hasSize(0)));

		mvc.perform(get("/api/events").header("Authorization", studentToken))
			.andExpect(jsonPath("$.content[0].title").value("Workshop"))
			.andExpect(jsonPath("$.content[0].attending").value(true))
			.andExpect(jsonPath("$.content[1].title").value("Concert"))
			.andExpect(jsonPath("$.content[1].attending").value(false))
			.andExpect(jsonPath("$.content[2].attending").value(true));
	}

	@Test
	void deletingAnEventRemovesItsParticipations() throws Exception {
		Event event = event("Workshop", 24, 26);
		mvc.perform(post(participation(event)).header("Authorization", studentToken)).andExpect(status().isOk());
		mvc.perform(delete("/api/events/" + event.getId()).header("Authorization", adminToken))
			.andExpect(status().isNoContent());
		mvc.perform(get("/api/events/attending").header("Authorization", studentToken))
			.andExpect(jsonPath("$", hasSize(0)));
		assertThat(participants.count()).isZero();
	}

}
