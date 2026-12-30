package com.campushub.controller;

import static com.campushub.support.TestTokens.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.campushub.model.AccountStatus;
import com.campushub.model.Club;
import com.campushub.model.Event;
import com.campushub.model.EventParticipant;
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.repository.ClubRepository;
import com.campushub.repository.EventParticipantRepository;
import com.campushub.repository.EventRepository;
import com.campushub.repository.UserRepository;
import com.campushub.service.AccessTokenService;

/** COD-159 / US-28: a Club Manager edits and deletes their own club's events (PUT and DELETE /api/events/{id}). */
@SpringBootTest
@AutoConfigureMockMvc
class ClubEventEditDeleteTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private ClubRepository clubs;

	@Autowired
	private EventRepository events;

	@Autowired
	private EventParticipantRepository participants;

	@Autowired
	private UserRepository users;

	@Autowired
	private AccessTokenService tokens;

	private User admin;

	private Club club;

	private User manager;

	private String managerToken;

	private String otherManagerToken;

	private String adminToken;

	@BeforeEach
	void setUp() {
		participants.deleteAll();
		events.deleteAll();
		clubs.deleteAll();
		admin = user(Role.UNIVERSITY_ADMIN);
		manager = user(Role.CLUB_MANAGER);
		User otherManager = user(Role.CLUB_MANAGER);
		club = clubs.save(new Club("Robotics Club", "Robots and code", manager, admin.getId(), Instant.now()));
		clubs.save(new Club("Chess Club", "Chess", otherManager, admin.getId(), Instant.now()));
		managerToken = token(manager);
		otherManagerToken = token(otherManager);
		adminToken = token(admin);
	}

	/** A new account each time, so roles changed by one test never leak into another. */
	private User user(Role role) {
		String email = "u-" + UUID.randomUUID() + "@metu.edu.tr";
		return users.save(new User(email, "x", "Ece Arslan", role, AccountStatus.ACTIVE, Instant.now()));
	}

	private String token(User user) {
		return bearer(tokens.issue(user).value());
	}

	/** Whole seconds, so the times sent back in a request match the stored ones exactly. */
	private static Instant inHours(int hours) {
		return Instant.now().plus(hours, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
	}

	private Event clubEvent(int capacity, int startsInHours) {
		Instant start = inHours(startsInHours);
		return events.save(Event.forClub(club, "Line Follower Workshop", "Build a line follower", "Lab A", start,
				start.plus(2, ChronoUnit.HOURS), capacity, manager.getId(), Instant.now()));
	}

	private Event officialEvent() {
		Instant start = inHours(72);
		return events.save(new Event("Orientation", "Welcome", "Library", start, start.plus(2, ChronoUnit.HOURS),
				"ODTÜ Library", true, admin.getId(), Instant.now()));
	}

	private static String body(String title, Instant start, Object capacity) {
		return """
				{"title": "%s", "description": " Build a faster robot ", "location": " Lab B ",
				 "startTime": "%s", "endTime": "%s", "capacity": %s}"""
			.formatted(title, start, start.plus(2, ChronoUnit.HOURS), capacity);
	}

	private ResultActions edit(Object id, String body, String token) throws Exception {
		return mvc.perform(put("/api/events/" + id).header("Authorization", token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	private ResultActions remove(Object id, String token) throws Exception {
		return mvc.perform(delete("/api/events/" + id).header("Authorization", token));
	}

	private void joinedBy(Event event, int students) {
		for (int i = 0; i < students; i++) {
			participants.save(new EventParticipant(event.getId(), user(Role.STUDENT).getId(), Instant.now()));
		}
	}

	// AC-01, AC-03

	@Test
	void theClubsManagerEditsItsEventAndItsQuota() throws Exception {
		Event event = clubEvent(10, 72);
		Instant start = inHours(96);

		edit(event.getId(), body(" Faster Robots ", start, 20), managerToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.title").value("Faster Robots"))
			.andExpect(jsonPath("$.description").value("Build a faster robot"))
			.andExpect(jsonPath("$.location").value("Lab B"))
			.andExpect(jsonPath("$.startTime").value(start.toString()))
			.andExpect(jsonPath("$.capacity").value(20))
			.andExpect(jsonPath("$.placesLeft").value(20))
			// The club still organises it.
			.andExpect(jsonPath("$.organizerName").value("Robotics Club"))
			.andExpect(jsonPath("$.clubId").value(club.getId()));

		Event saved = events.findById(event.getId()).orElseThrow();
		assertThat(saved.getTitle()).isEqualTo("Faster Robots");
		assertThat(saved.getCapacity()).isEqualTo(20);
	}

	@Test
	void withoutACapacityTheQuotaStaysAsItIs() throws Exception {
		Event event = clubEvent(10, 72);
		edit(event.getId(), body("Workshop", event.getStartTime(), null), managerToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.capacity").value(10));
	}

	@Test
	void theQuotaCannotBeLowerThanTheStudentsWhoHaveJoined() throws Exception {
		Event event = clubEvent(10, 72);
		joinedBy(event, 3);

		edit(event.getId(), body("Workshop", event.getStartTime(), 2), managerToken).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.fieldErrors.capacity").value(
					"The maximum number of participants cannot be lower than the number who have already joined (3)."));
		assertThat(events.findById(event.getId()).orElseThrow().getCapacity()).isEqualTo(10);

		edit(event.getId(), body("Workshop", event.getStartTime(), 3), managerToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.capacity").value(3))
			.andExpect(jsonPath("$.placesLeft").value(0));
	}

	// AC-02

	@Test
	void theRulesOfUs24ApplyToo() throws Exception {
		Event soon = clubEvent(10, 20);
		edit(soon.getId(), body("Workshop", soon.getStartTime(), 10), managerToken).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("EVENT_EDIT_CLOSED"));

		Event later = clubEvent(10, 72);
		edit(later.getId(), body("Workshop", inHours(23), 10), managerToken).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors.startTime").value("A new start time must be at least 24 hours away."));
	}

	@Test
	void theClubsManagerDeletesItsEventAtAnyTime() throws Exception {
		Event event = clubEvent(10, 20);
		joinedBy(event, 2);

		remove(event.getId(), managerToken).andExpect(status().isNoContent());

		assertThat(events.findById(event.getId())).isEmpty();
		mvc.perform(get("/api/events/" + event.getId()).header("Authorization", managerToken))
			.andExpect(status().isNotFound());
	}

	// AC-04

	@Test
	void anotherClubsManagerCannotEditOrDeleteIt() throws Exception {
		Event event = clubEvent(10, 72);

		edit(event.getId(), body("Hacked", event.getStartTime(), 5), otherManagerToken)
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		remove(event.getId(), otherManagerToken).andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		Event unchanged = events.findById(event.getId()).orElseThrow();
		assertThat(unchanged.getTitle()).isEqualTo("Line Follower Workshop");
		assertThat(unchanged.getCapacity()).isEqualTo(10);
	}

	@Test
	void aClubManagerCannotEditOrDeleteAnOfficialEvent() throws Exception {
		Event event = officialEvent();

		edit(event.getId(), body("Hacked", event.getStartTime(), 5), managerToken).andExpect(status().isForbidden());
		remove(event.getId(), managerToken).andExpect(status().isForbidden());

		assertThat(events.findById(event.getId()).orElseThrow().getTitle()).isEqualTo("Orientation");
	}

	@Test
	void studentsStillCannotEditOrDelete() throws Exception {
		Event event = clubEvent(10, 72);
		String student = token(user(Role.STUDENT));

		edit(event.getId(), body("Hacked", event.getStartTime(), 5), student).andExpect(status().isForbidden());
		remove(event.getId(), student).andExpect(status().isForbidden());
	}

	@Test
	void aUniversityAdminStillManagesClubEventsAndOfficialEventsKeepNoLimit() throws Exception {
		Event event = clubEvent(10, 72);
		edit(event.getId(), body("Workshop", event.getStartTime(), 15), adminToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.capacity").value(15));

		Event official = officialEvent();
		edit(official.getId(), body("Orientation", official.getStartTime(), 15), adminToken)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.capacity").value(nullValue()));

		remove(event.getId(), adminToken).andExpect(status().isNoContent());
	}

}
