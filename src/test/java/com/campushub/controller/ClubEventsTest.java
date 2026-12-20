package com.campushub.controller;

import static com.campushub.support.TestTokens.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.repository.ClubRepository;
import com.campushub.repository.EventParticipantRepository;
import com.campushub.repository.EventRepository;
import com.campushub.repository.UserRepository;
import com.campushub.service.AccessTokenService;

/** COD-17 / US-09: a Club Manager creates club events with a participation quota; joining stops when it is full. */
@SpringBootTest
@AutoConfigureMockMvc
class ClubEventsTest {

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
		User admin = user(Role.UNIVERSITY_ADMIN);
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

	private String student() {
		return token(user(Role.STUDENT));
	}

	private static String body(String title, String location, Object capacity) {
		Instant start = Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
		return """
				{"title": "%s", "description": " Build a line follower ", "location": "%s",
				 "startTime": "%s", "endTime": "%s", "capacity": %s}"""
			.formatted(title, location, start, start.plus(2, ChronoUnit.HOURS), capacity);
	}

	private ResultActions create(Object clubId, String body, String token) throws Exception {
		return mvc.perform(post("/api/clubs/" + clubId + "/events").header("Authorization", token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	private ResultActions join(long eventId, String token) throws Exception {
		return mvc.perform(post("/api/events/" + eventId + "/participation").header("Authorization", token));
	}

	/** Creates a club event through the API and answers its id. */
	private long clubEvent(int capacity) throws Exception {
		create(club.getId(), body("Workshop", "Lab A", capacity), managerToken).andExpect(status().isOk());
		return events.findAll().stream().filter((e) -> e.getClubId() != null).findFirst().orElseThrow().getId();
	}

	// AC-01, AC-03

	@Test
	void theClubsManagerCreatesAnEventWithAQuota() throws Exception {
		create(club.getId(), body(" Line Follower Workshop ", " Lab A ", 25), managerToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.id").isNumber())
			.andExpect(jsonPath("$.title").value("Line Follower Workshop"))
			.andExpect(jsonPath("$.description").value("Build a line follower"))
			.andExpect(jsonPath("$.location").value("Lab A"))
			// The club organises it; it is not an official campus event.
			.andExpect(jsonPath("$.organizerName").value("Robotics Club"))
			.andExpect(jsonPath("$.official").value(false))
			.andExpect(jsonPath("$.clubId").value(club.getId()))
			.andExpect(jsonPath("$.capacity").value(25))
			.andExpect(jsonPath("$.placesLeft").value(25))
			.andExpect(jsonPath("$.participantCount").value(0));

		Event saved = events.findAll().get(0);
		assertThat(saved.getClubId()).isEqualTo(club.getId());
		assertThat(saved.getCreatedBy()).isEqualTo(manager.getId());
		// It is an event like every other: it shows in the list.
		mvc.perform(get("/api/events").header("Authorization", student()))
			.andExpect(jsonPath("$.content[0].title").value("Line Follower Workshop"));
	}

	@Test
	void onlyTheClubsManagerCreatesItsEvents() throws Exception {
		String body = body("Workshop", "Lab A", 10);
		create(club.getId(), body, otherManagerToken).andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		create(club.getId(), body, student()).andExpect(status().isForbidden());
		create(club.getId(), body, adminToken).andExpect(status().isForbidden());
		// The role is checked first: even an invalid body gets 403, not 400.
		create(club.getId(), "{}", student()).andExpect(status().isForbidden());
		assertThat(events.count()).isZero();
	}

	// AC-02, AC-03

	@Test
	void titleTimeLocationAndQuotaAreRequired() throws Exception {
		create(club.getId(), "{\"title\": \" \", \"description\": \"x\", \"location\": \"\"}", managerToken)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.fieldErrors.title").value("Title is required."))
			.andExpect(jsonPath("$.fieldErrors.location").value("Location is required."))
			.andExpect(jsonPath("$.fieldErrors.startTime").value("Start time is required."))
			.andExpect(jsonPath("$.fieldErrors.endTime").value("End time is required."))
			.andExpect(jsonPath("$.fieldErrors.capacity").value("Maximum number of participants is required."));

		create(club.getId(), body("Workshop", "Lab A", 0), managerToken).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors.capacity").value("Maximum number of participants must be at least 1."));
		create(club.getId(), body("Workshop", "Lab A", 10_001), managerToken).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors.capacity").value("Maximum number of participants can be at most 10000."));
		assertThat(events.count()).isZero();
	}

	@Test
	void theStartMustBeInTheFutureAndTheEndAfterIt() throws Exception {
		Instant past = Instant.now().minus(1, ChronoUnit.HOURS);
		String body = """
				{"title": "Workshop", "description": "x", "location": "Lab A",
				 "startTime": "%s", "endTime": "%s", "capacity": 5}""".formatted(past, past.minus(1, ChronoUnit.HOURS));
		create(club.getId(), body, managerToken).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors.startTime").value("Start time must be in the future."))
			.andExpect(jsonPath("$.fieldErrors.endTime").value("End time must be after the start time."));
	}

	// AC-04, AC-05

	@Test
	void theEventPageShowsThePlacesLeftAndJoiningStopsWhenFull() throws Exception {
		long id = clubEvent(2);
		String first = student();
		String second = student();
		String third = student();

		join(id, first).andExpect(status().isOk()).andExpect(jsonPath("$.placesLeft").value(1));
		mvc.perform(get("/api/events/" + id).header("Authorization", third))
			.andExpect(jsonPath("$.capacity").value(2))
			.andExpect(jsonPath("$.placesLeft").value(1))
			.andExpect(jsonPath("$.participantCount").value(1));

		join(id, second).andExpect(status().isOk()).andExpect(jsonPath("$.placesLeft").value(0));
		join(id, third).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("EVENT_FULL"))
			.andExpect(jsonPath("$.detail").value("This event is full. No places are left."));
		assertThat(participants.countByEventId(id)).isEqualTo(2);

		// Someone who already joined still hears "already joined", not "full".
		join(id, first).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_JOINED"));
	}

	@Test
	void cancellingFreesAPlace() throws Exception {
		long id = clubEvent(1);
		String first = student();
		String second = student();
		join(id, first).andExpect(status().isOk());
		join(id, second).andExpect(jsonPath("$.code").value("EVENT_FULL"));

		mvc.perform(delete("/api/events/" + id + "/participation").header("Authorization", first))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.placesLeft").value(1));
		join(id, second).andExpect(status().isOk()).andExpect(jsonPath("$.placesLeft").value(0));
	}

	@Test
	void officialCampusEventsHaveNoLimit() throws Exception {
		Instant start = Instant.now().plus(2, ChronoUnit.DAYS);
		Event campus = events.save(new Event("Career Fair", "Companies", "KKM", start, start.plus(3, ChronoUnit.HOURS),
				"ODTÜ Career Centre", true, manager.getId(), Instant.now()));
		mvc.perform(get("/api/events/" + campus.getId()).header("Authorization", student()))
			.andExpect(jsonPath("$.clubId").value(nullValue()))
			.andExpect(jsonPath("$.capacity").value(nullValue()))
			.andExpect(jsonPath("$.placesLeft").value(nullValue()));
		for (int i = 0; i < 3; i++) {
			join(campus.getId(), student()).andExpect(status().isOk());
		}
	}

	@Test
	void unknownOrNonNumericClubsAreNotFound() throws Exception {
		create(999_999, body("Workshop", "Lab A", 5), managerToken).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		create("abc", body("Workshop", "Lab A", 5), managerToken).andExpect(status().isNotFound());
	}

	@Test
	void deletingAClubDeletesItsEvents() throws Exception {
		long id = clubEvent(5);
		join(id, student());
		mvc.perform(delete("/api/clubs/" + club.getId()).header("Authorization", adminToken))
			.andExpect(status().isNoContent());
		assertThat(events.findById(id)).isEmpty();
		assertThat(participants.countByEventId(id)).isZero();
	}

	@Test
	void needsSigningIn() throws Exception {
		mvc.perform(post("/api/clubs/" + club.getId() + "/events").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isUnauthorized());
	}

}
