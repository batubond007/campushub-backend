package com.campushub.controller;

import static org.assertj.core.api.Assertions.assertThat;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.campushub.model.AccountStatus;
import com.campushub.model.Club;
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.repository.ClubRepository;
import com.campushub.repository.UserRepository;
import com.campushub.security.DeveloperAdmins;

/**
 * COD-133: Developer Admins come from APP_DEVELOPER_ADMIN_EMAILS (set here like on the server, with odd spacing and
 * case on purpose) and can do everything every other role can; nobody else gets the role.
 */
@SpringBootTest(properties = "APP_DEVELOPER_ADMIN_EMAILS= Dev.Admin@METU.edu.tr , ,pending.dev@metu.edu.tr")
@AutoConfigureMockMvc
class DeveloperAdminTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private UserRepository users;

	@Autowired
	private ClubRepository clubs;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private DeveloperAdmins developerAdmins;

	private User developer;

	@BeforeEach
	void setUp() {
		clubs.deleteAll();
		developer = users.findByEmail("dev.admin@metu.edu.tr").orElseGet(() -> user("dev.admin@metu.edu.tr", Role.STUDENT));
	}

	private User user(String email, Role role) {
		return users.save(new User(email, passwordEncoder.encode("Demo1234"), "Dev Admin", role, AccountStatus.ACTIVE,
				Instant.now()));
	}

	private static String unique(String name) {
		return name + "-" + UUID.randomUUID() + "@metu.edu.tr";
	}

	private MvcResult login(String email) throws Exception {
		return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\": \"%s\", \"password\": \"Demo1234\"}".formatted(email))).andReturn();
	}

	private String bearer(String email) throws Exception {
		String json = login(email).getResponse().getContentAsString();
		return "Bearer " + com.jayway.jsonpath.JsonPath.read(json, "$.accessToken");
	}

	private MvcResult send(MockHttpServletRequestBuilder request, String token, String body) throws Exception {
		return mvc.perform(request.header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content(body))
			.andReturn();
	}

	private static String event() {
		Instant start = Instant.now().plus(3, ChronoUnit.DAYS);
		return """
				{"title": "Hackathon", "description": "Code", "location": "Culture Center",
				 "startTime": "%s", "endTime": "%s"}""".formatted(start, start.plus(2, ChronoUnit.HOURS));
	}

	@Test
	void aListedVerifiedUserIsADeveloperAdminWithoutChangingTheStoredRole() throws Exception {
		MvcResult result = login("dev.admin@metu.edu.tr");
		assertThat(result.getResponse().getStatus()).isEqualTo(200);
		assertThat(result.getResponse().getContentAsString()).contains("\"role\":\"DEVELOPER_ADMIN\"");

		mvc.perform(get("/api/me").header("Authorization", bearer("dev.admin@metu.edu.tr")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.role").value("DEVELOPER_ADMIN"));
		// AC-05: the role lives only in the configuration, never in the database.
		assertThat(users.findById(developer.getId()).orElseThrow().getRole()).isEqualTo(Role.STUDENT);
	}

	@Test
	void aDeveloperAdminCanDoWhatEveryOtherRoleCan() throws Exception {
		String token = bearer("dev.admin@metu.edu.tr");
		User manager = user(unique("manager"), Role.CLUB_MANAGER);
		Club club = clubs.save(new Club("Robotics Club", "Robots", manager, manager.getId(), Instant.now()));

		// University Admin: create an event (per-URL rule and @PreAuthorize) and a club.
		assertThat(send(post("/api/events"), token, event()).getResponse().getStatus()).isEqualTo(200);
		User student = user(unique("student"), Role.STUDENT);
		assertThat(send(post("/api/clubs"), token, """
				{"name": "Chess Club", "description": "Chess", "managerEmail": "%s"}""".formatted(student.getEmail()))
			.getResponse()
			.getStatus()).isEqualTo(200);
		// Club Manager, for a club they do not manage: edit it and post an announcement.
		assertThat(send(put("/api/clubs/" + club.getId()), token, """
				{"name": "Robotics Club", "description": "Robots and code"}""").getResponse().getStatus()).isEqualTo(200);
		assertThat(send(post("/api/clubs/" + club.getId() + "/announcements"), token, """
				{"title": "Meeting", "body": "Friday 5 pm"}""").getResponse().getStatus()).isEqualTo(200);
		// Student: create a study group.
		assertThat(send(post("/api/study-groups"), token, """
				{"name": "Calculus", "course": "MATH 119", "description": "Weekly"}""").getResponse().getStatus())
			.isEqualTo(200);
	}

	@Test
	void usersNotInTheListNeverGetTheRole() throws Exception {
		String token = bearer(user(unique("someone"), Role.STUDENT).getEmail());

		mvc.perform(get("/api/me").header("Authorization", token)).andExpect(jsonPath("$.role").value("STUDENT"));
		MvcResult result = send(post("/api/events"), token, event());
		assertThat(result.getResponse().getStatus()).isEqualTo(403);
		assertThat(result.getResponse().getContentAsString()).contains("\"code\":\"FORBIDDEN\"");
	}

	@Test
	void anUnverifiedAccountOnTheListIsNotADeveloperAdmin() {
		User pending = users.save(new User("pending.dev@metu.edu.tr", "x", "Pending Dev", Role.STUDENT,
				AccountStatus.PENDING_VERIFICATION, Instant.now()));
		assertThat(developerAdmins.isDeveloperAdmin(pending)).isFalse();
		assertThat(developerAdmins.roleOf(pending)).isEqualTo(Role.STUDENT);
		assertThat(developerAdmins.isDeveloperAdmin(developer)).isTrue();
	}

}
