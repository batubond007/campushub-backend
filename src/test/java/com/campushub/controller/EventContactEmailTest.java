package com.campushub.controller;

import static com.campushub.support.TestTokens.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.campushub.model.AccountStatus;
import com.campushub.model.Club;
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.repository.ClubRepository;
import com.campushub.repository.EventParticipantRepository;
import com.campushub.repository.EventRepository;
import com.campushub.repository.UserRepository;
import com.campushub.service.AccessTokenService;
import com.jayway.jsonpath.JsonPath;

/** COD-160 / US-29: an optional contact e-mail when an event is created or edited, shown on its page. */
@SpringBootTest
@AutoConfigureMockMvc
class EventContactEmailTest {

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

	private String adminToken;

	private String managerToken;

	private String studentToken;

	@BeforeEach
	void setUp() {
		participants.deleteAll();
		events.deleteAll();
		clubs.deleteAll();
		User admin = user(Role.UNIVERSITY_ADMIN);
		User manager = user(Role.CLUB_MANAGER);
		club = clubs.save(new Club("Robotics Club", "Robots and code", manager, admin.getId(), Instant.now()));
		adminToken = token(admin);
		managerToken = token(manager);
		studentToken = token(user(Role.STUDENT));
	}

	/** A new account each time, so roles changed by one test never leak into another. */
	private User user(Role role) {
		String email = "u-" + UUID.randomUUID() + "@metu.edu.tr";
		return users.save(new User(email, "x", "Ece Arslan", role, AccountStatus.ACTIVE, Instant.now()));
	}

	private String token(User user) {
		return bearer(tokens.issue(user).value());
	}

	private static final Instant START = Instant.now().plus(5, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

	/** {@code contactEmail} is left out when {@code null}. */
	private static String body(Object contactEmail, String extra) {
		String contact = (contactEmail == null) ? "" : ", \"contactEmail\": \"%s\"".formatted(contactEmail);
		return """
				{"title": "Career Talk", "description": "Meet alumni", "location": "Hall A",
				 "startTime": "%s", "endTime": "%s"%s%s}""".formatted(START, START.plus(2, ChronoUnit.HOURS), contact,
				extra);
	}

	private ResultActions send(MockHttpServletRequestBuilder request, String body, String token) throws Exception {
		return mvc.perform(request.header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private long createOfficial(String body) throws Exception {
		MvcResult result = send(post("/api/events"), body, adminToken).andExpect(status().isOk()).andReturn();
		return ((Number) JsonPath.read(result.getResponse().getContentAsString(), "$.id")).longValue();
	}

	private ResultActions open(long id) throws Exception {
		return mvc.perform(get("/api/events/" + id).header("Authorization", studentToken));
	}

	// AC-01, AC-02

	@Test
	void aContactEmailGivenWhenCreatingAnEventIsShownOnItsPage() throws Exception {
		long id = createOfficial(body("careers@metu.edu.tr", ""));

		open(id).andExpect(status().isOk()).andExpect(jsonPath("$.contactEmail").value("careers@metu.edu.tr"));
		assertThat(events.findById(id).orElseThrow().getContactEmail()).isEqualTo("careers@metu.edu.tr");
	}

	@Test
	void theContactEmailIsOptional() throws Exception {
		long id = createOfficial(body(null, ""));
		open(id).andExpect(jsonPath("$.contactEmail").value(nullValue()));

		long blank = createOfficial(body("", ""));
		open(blank).andExpect(jsonPath("$.contactEmail").value(nullValue()));
	}

	@Test
	void aClubManagerAddsOneToAClubEvent() throws Exception {
		send(post("/api/clubs/" + club.getId() + "/events"), body("robotics@metu.edu.tr", ", \"capacity\": 20"),
				managerToken)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.contactEmail").value("robotics@metu.edu.tr"));
	}

	@Test
	void editingSetsChangesAndRemovesIt() throws Exception {
		long id = createOfficial(body(null, ""));

		send(put("/api/events/" + id), body("talks@metu.edu.tr", ""), adminToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.contactEmail").value("talks@metu.edu.tr"));
		send(put("/api/events/" + id), body("alumni@metu.edu.tr", ""), adminToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.contactEmail").value("alumni@metu.edu.tr"));
		// Left out (or blank), it is removed: every field is sent again when an event is edited.
		send(put("/api/events/" + id), body(null, ""), adminToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.contactEmail").value(nullValue()));
		assertThat(events.findById(id).orElseThrow().getContactEmail()).isNull();
	}

	@Test
	void anInvalidContactEmailIsRejected() throws Exception {
		for (String wrong : new String[] { "careers", "careers@metu", "two words@metu.edu.tr" }) {
			send(post("/api/events"), body(wrong, ""), adminToken).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors.contactEmail").value("Please enter a valid e-mail address."));
		}
		String tooLong = "a".repeat(250) + "@metu.edu.tr";
		send(post("/api/events"), body(tooLong, ""), adminToken).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors.contactEmail").exists());
		assertThat(events.count()).isZero();
	}

}
