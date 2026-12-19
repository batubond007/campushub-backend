package com.campushub.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import com.campushub.model.Club;
import com.campushub.model.Event;
import com.campushub.model.EventParticipant;
import com.campushub.model.RefreshToken;
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.repository.ClubRepository;
import com.campushub.repository.EventParticipantRepository;
import com.campushub.repository.EventRepository;
import com.campushub.repository.RefreshTokenRepository;
import com.campushub.repository.UserRepository;

/** Test tools: /api/test/** deletes test accounts when CAMPUSHUB_TEST_TOOLS_KEY is set. */
@SpringBootTest(properties = "campushub.test-tools.key=" + TestToolsTest.KEY)
@AutoConfigureMockMvc
class TestToolsTest {

	static final String KEY = "test-tools-key-0123456789";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private UserRepository users;

	@Autowired
	private ClubRepository clubs;

	@Autowired
	private EventRepository events;

	@Autowired
	private EventParticipantRepository participants;

	@Autowired
	private RefreshTokenRepository refreshTokens;

	private User admin;

	@BeforeEach
	void setUp() {
		participants.deleteAll();
		clubs.deleteAll();
		events.deleteAll();
		refreshTokens.deleteAll();
		users.deleteAll();
		admin = user("e100001@metu.edu.tr", Role.UNIVERSITY_ADMIN);
		user("ayse.yilmaz@metu.edu.tr", Role.STUDENT);
	}

	private User user(String email, Role role) {
		return users.save(new User(email, "x", email, role, AccountStatus.ACTIVE, Instant.now()));
	}

	@Test
	void listsOnlyStudentNumberAccounts() throws Exception {
		user("e274020@metu.edu.tr", Role.STUDENT);
		user("e243543@metu.edu.tr", Role.STUDENT);
		user("e12345@metu.edu.tr", Role.STUDENT); // five digits: not a student number

		mvc.perform(get("/api/test/student-accounts").header("X-Test-Key", KEY))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(3)))
			.andExpect(jsonPath("$[0].email").value("e100001@metu.edu.tr"))
			.andExpect(jsonPath("$[1].email").value("e274020@metu.edu.tr"))
			.andExpect(jsonPath("$[2].email").value("e243543@metu.edu.tr"));
		assertThat(users.count()).isEqualTo(5); // listing deletes nothing
	}

	@Test
	void deletesAllStudentNumberAccountsButKeepsAdminsAndClubManagers() throws Exception {
		User student = user("e243543@metu.edu.tr", Role.STUDENT);
		User manager = user("e274020@metu.edu.tr", Role.CLUB_MANAGER);
		clubs.save(new Club("ODTÜ Robotics Club", "Robots.", manager, admin.getId(), Instant.now()));
		refreshTokens.save(new RefreshToken("hash-1", student.getId(), Instant.now().plus(1, ChronoUnit.DAYS),
				Instant.now()));
		Instant now = Instant.now();
		Event event = events.save(new Event("Workshop", "About it.", "Library", now.plus(1, ChronoUnit.DAYS),
				now.plus(2, ChronoUnit.DAYS), "ODTÜ Library", true, admin.getId(), now));
		participants.save(new EventParticipant(event.getId(), student.getId(), now));

		mvc.perform(delete("/api/test/student-accounts").header("X-Test-Key", KEY))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.deleted", hasSize(1)))
			.andExpect(jsonPath("$.deleted[0]").value("e243543@metu.edu.tr"))
			.andExpect(jsonPath("$.skipped", hasSize(2)))
			.andExpect(jsonPath("$.skipped[0].email").value("e100001@metu.edu.tr"))
			.andExpect(jsonPath("$.skipped[0].reason").value("Admin accounts are never deleted by the test tools."))
			.andExpect(jsonPath("$.skipped[1].email").value("e274020@metu.edu.tr"))
			.andExpect(jsonPath("$.skipped[1].reason")
				.value("Manages ODTÜ Robotics Club. Change the club's manager (or delete the club) first."));

		assertThat(users.findByEmail("e243543@metu.edu.tr")).isEmpty();
		assertThat(users.findByEmail("ayse.yilmaz@metu.edu.tr")).isPresent();
		assertThat(users.findByEmail("e274020@metu.edu.tr")).isPresent();
		// Its session and event participation went with it.
		assertThat(refreshTokens.count()).isZero();
		assertThat(participants.count()).isZero();
	}

	@Test
	void deletesOneAccountByEmail() throws Exception {
		user("e243543@metu.edu.tr", Role.STUDENT);
		mvc.perform(delete("/api/test/delete-user-by-email").param("email", " E243543@metu.edu.tr ")
			.header("X-Test-Key", KEY))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.deleted[0]").value("e243543@metu.edu.tr"));
		assertThat(users.findByEmail("e243543@metu.edu.tr")).isEmpty();

		mvc.perform(delete("/api/test/delete-user-by-email").param("email", "e243543@metu.edu.tr")
			.header("X-Test-Key", KEY))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.detail").value("There is no account with this e-mail address."));
		mvc.perform(delete("/api/test/delete-user-by-email").param("email", "e100001@metu.edu.tr")
			.header("X-Test-Key", KEY))
			.andExpect(status().isBadRequest());
		assertThat(users.findByEmail("e100001@metu.edu.tr")).isPresent();
	}

	@Test
	void needsTheKey() throws Exception {
		user("e243543@metu.edu.tr", Role.STUDENT);
		mvc.perform(delete("/api/test/student-accounts")).andExpect(status().isForbidden());
		mvc.perform(delete("/api/test/student-accounts").header("X-Test-Key", "wrong-key-0123456789"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		mvc.perform(get("/api/test/student-accounts")).andExpect(status().isForbidden());
		assertThat(users.findByEmail("e243543@metu.edu.tr")).isPresent();
	}

}
