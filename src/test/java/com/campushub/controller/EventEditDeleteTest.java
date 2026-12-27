package com.campushub.controller;

import static com.campushub.support.TestTokens.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.campushub.model.AccountStatus;
import com.campushub.model.Event;
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.repository.EventRepository;
import com.campushub.repository.UserRepository;
import com.campushub.service.AccessTokenService;

/** COD-129 / US-24: PUT and DELETE /api/events/{id} (University Admins only). */
@SpringBootTest
@AutoConfigureMockMvc
class EventEditDeleteTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private EventRepository events;

	@Autowired
	private UserRepository users;

	@Autowired
	private AccessTokenService tokens;

	private User admin;

	private String adminToken;

	private String studentToken;

	@BeforeEach
	void setUp() {
		events.deleteAll();
		admin = users.findByEmail("admin@metu.edu.tr")
			.orElseGet(() -> users.save(new User("admin@metu.edu.tr", "x", "Zeynep Demir", Role.UNIVERSITY_ADMIN,
					AccountStatus.ACTIVE, Instant.now())));
		User student = users.findByEmail("student@metu.edu.tr")
			.orElseGet(() -> users.save(new User("student@metu.edu.tr", "x", "Ayşe Yılmaz", Role.STUDENT,
					AccountStatus.ACTIVE, Instant.now())));
		adminToken = bearer(tokens.issue(admin).value());
		studentToken = bearer(tokens.issue(student).value());
	}

	private Event event(String title, int startsInHours, int endsInHours) {
		// Whole seconds, so the times sent back in a request match the stored ones exactly.
		Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
		return events.save(new Event(title, "About " + title, "Library", now.plus(startsInHours, ChronoUnit.HOURS),
				now.plus(endsInHours, ChronoUnit.HOURS), "ODTÜ Library", true, admin.getId(), now));
	}

	private static String body(String title, Instant start, Instant end) {
		return """
				{"title": "%s", "description": " New description ", "location": " Hall B ",
				 "startTime": "%s", "endTime": "%s"}""".formatted(title, start, end);
	}

	private ResultActions edit(Object id, String body, String token) throws Exception {
		return mvc.perform(put("/api/events/" + id).header("Authorization", token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	private ResultActions remove(Object id, String token) throws Exception {
		return mvc.perform(delete("/api/events/" + id).header("Authorization", token));
	}

	private static Instant inDays(int days) {
		return Instant.now().plus(days, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
	}

	@Test
	void adminEditsAnEventAndTheChangeIsSaved() throws Exception {
		Event event = event("Workshop", 48, 50);
		Instant start = inDays(3);

		edit(event.getId(), body(" Renamed Workshop ", start, start.plus(2, ChronoUnit.HOURS)), adminToken)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(event.getId()))
			.andExpect(jsonPath("$.title").value("Renamed Workshop"))
			.andExpect(jsonPath("$.description").value("New description"))
			.andExpect(jsonPath("$.location").value("Hall B"))
			.andExpect(jsonPath("$.startTime").value(start.toString()))
			// The organizer stays the original one.
			.andExpect(jsonPath("$.organizerName").value("ODTÜ Library"))
			.andExpect(jsonPath("$.ended").value(false))
			.andExpect(jsonPath("$.editable").value(true));

		mvc.perform(get("/api/events/" + event.getId()).header("Authorization", studentToken))
			.andExpect(jsonPath("$.title").value("Renamed Workshop"));
	}

	@Test
	void anEndedEventCannotBeEdited() throws Exception {
		Event event = event("Orientation Day", -10, -2);
		Instant start = inDays(1);
		edit(event.getId(), body("Again", start, start.plus(1, ChronoUnit.HOURS)), adminToken)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("EVENT_ENDED"));
		assertThat(events.findById(event.getId()).orElseThrow().getTitle()).isEqualTo("Orientation Day");
	}

	@Test
	void editUsesTheSameFieldRulesAsCreate() throws Exception {
		Event event = event("Workshop", 48, 50);
		edit(event.getId(), "{\"title\": \"\", \"description\": \"x\"}", adminToken).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.fieldErrors.title").value("Title is required."))
			.andExpect(jsonPath("$.fieldErrors.location").value("Location is required."));

		// A new start time follows the stricter edit rule (see the next tests); the end must still come after it.
		Instant past = Instant.now().minus(1, ChronoUnit.HOURS);
		edit(event.getId(), body("Workshop", past, past.minus(1, ChronoUnit.HOURS)), adminToken)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors.startTime").value("A new start time must be at least 24 hours away."))
			.andExpect(jsonPath("$.fieldErrors.endTime").value("End time must be after the start time."));
	}

	@Test
	void editingClosesTwentyFourHoursBeforeTheStart() throws Exception {
		// COD-136: an event that starts in less than 24 hours, or has already started, cannot be edited.
		for (int startsInHours : new int[] { 23, -1 }) {
			Event event = event("Live Session", startsInHours, startsInHours + 3);
			Instant start = inDays(3);
			edit(event.getId(), body("Moved", start, start.plus(1, ChronoUnit.HOURS)), adminToken)
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("EVENT_EDIT_CLOSED"))
				.andExpect(jsonPath("$.detail").value("This event starts in less than 24 hours and can no longer be edited."));
			assertThat(events.findById(event.getId()).orElseThrow().getTitle()).isEqualTo("Live Session");
		}
	}

	@Test
	void aNewStartTimeMustBeAtLeastTwentyFourHoursAway() throws Exception {
		// COD-153 (Sprint 2 review finding 2): an event cannot be moved into the last 24 hours before its start.
		Event event = event("Workshop", 48, 50);
		Instant tooSoon = Instant.now().plus(23, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
		edit(event.getId(), body("Moved", tooSoon, tooSoon.plus(2, ChronoUnit.HOURS)), adminToken)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.fieldErrors.startTime").value("A new start time must be at least 24 hours away."));
		assertThat(events.findById(event.getId()).orElseThrow().getTitle()).isEqualTo("Workshop");

		// Keeping the start time is still allowed, and so is a new one more than 24 hours away.
		edit(event.getId(), body("Renamed", event.getStartTime(), event.getEndTime()), adminToken)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.title").value("Renamed"));
		Instant later = Instant.now().plus(25, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
		edit(event.getId(), body("Moved", later, later.plus(2, ChronoUnit.HOURS)), adminToken)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.startTime").value(later.toString()));
	}

	@Test
	void adminDeletesAnEventAndItIsGone() throws Exception {
		Event event = event("Workshop", 24, 26);
		remove(event.getId(), adminToken).andExpect(status().isNoContent());

		assertThat(events.findById(event.getId())).isEmpty();
		mvc.perform(get("/api/events/" + event.getId()).header("Authorization", studentToken))
			.andExpect(status().isNotFound());
		mvc.perform(get("/api/events").header("Authorization", studentToken))
			.andExpect(jsonPath("$.totalElements").value(0));
	}

	@Test
	void unknownOrNonNumericIdIsNotFound() throws Exception {
		Instant start = inDays(1);
		for (String id : new String[] { "999999", "abc" }) {
			edit(id, body("X", start, start.plus(1, ChronoUnit.HOURS)), adminToken).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
			remove(id, adminToken).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
		}
	}

	@Test
	void otherRolesCannotEditOrDelete() throws Exception {
		Event event = event("Workshop", 24, 26);
		Instant start = inDays(1);
		edit(event.getId(), body("Hacked", start, start.plus(1, ChronoUnit.HOURS)), studentToken)
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		// The role is checked first: even an invalid body gets 403, not 400.
		edit(event.getId(), "{}", studentToken).andExpect(status().isForbidden());
		remove(event.getId(), studentToken).andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		assertThat(events.findById(event.getId()).orElseThrow().getTitle()).isEqualTo("Workshop");
	}

	@Test
	void needsSigningIn() throws Exception {
		mvc.perform(delete("/api/events/1")).andExpect(status().isUnauthorized());
		mvc.perform(put("/api/events/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isUnauthorized());
	}

}
