package com.campushub.controller;

import static com.campushub.support.TestTokens.bearer;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.campushub.model.AccountStatus;
import com.campushub.model.Club;
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.repository.ClubMemberRepository;
import com.campushub.repository.ClubRepository;
import com.campushub.repository.UserRepository;
import com.campushub.service.AccessTokenService;

/** COD-158 / US-27: GET /api/me/joined-clubs, the "My clubs" list on the Clubs page. */
@SpringBootTest
@AutoConfigureMockMvc
class MyClubsTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private ClubRepository clubs;

	@Autowired
	private ClubMemberRepository members;

	@Autowired
	private UserRepository users;

	@Autowired
	private AccessTokenService tokens;

	private User admin;

	private String studentToken;

	@BeforeEach
	void setUp() {
		members.deleteAll();
		clubs.deleteAll();
		admin = user(Role.UNIVERSITY_ADMIN);
		studentToken = token(user(Role.STUDENT));
	}

	/** A new account each time, so roles changed by one test never leak into another. */
	private User user(Role role) {
		String email = "u-" + UUID.randomUUID() + "@metu.edu.tr";
		return users.save(new User(email, "x", "Deniz Kaya", role, AccountStatus.ACTIVE, Instant.now()));
	}

	private String token(User user) {
		return bearer(tokens.issue(user).value());
	}

	/** Every club needs its own Club Manager. */
	private Club club(String name) {
		return clubs.save(new Club(name, "About " + name, user(Role.CLUB_MANAGER), admin.getId(), Instant.now()));
	}

	private ResultActions myClubs(String token) throws Exception {
		return mvc.perform(get("/api/me/joined-clubs").header("Authorization", token));
	}

	private void join(Club club, String token) throws Exception {
		mvc.perform(post("/api/clubs/" + club.getId() + "/membership").header("Authorization", token))
			.andExpect(status().isOk());
	}

	private void leave(Club club, String token) throws Exception {
		mvc.perform(delete("/api/clubs/" + club.getId() + "/membership").header("Authorization", token))
			.andExpect(status().isOk());
	}

	// AC-01

	@Test
	void onlyTheClubsTheStudentJoinedAreListedAToZ() throws Exception {
		Club robotics = club("Robotics Club");
		club("Chess Club");
		Club art = club("Art Club");
		join(robotics, studentToken);
		join(art, studentToken);
		// Another student's clubs do not show.
		join(club("Debate Club"), token(user(Role.STUDENT)));

		myClubs(studentToken).andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(2)))
			.andExpect(jsonPath("$[0].name").value("Art Club"))
			.andExpect(jsonPath("$[1].name").value("Robotics Club"))
			.andExpect(jsonPath("$[1].id").value(robotics.getId()));
	}

	// AC-02

	@Test
	void aClubAppearsAfterJoiningAndDisappearsAfterLeaving() throws Exception {
		Club robotics = club("Robotics Club");

		join(robotics, studentToken);
		myClubs(studentToken).andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].name").value("Robotics Club"));

		leave(robotics, studentToken);
		myClubs(studentToken).andExpect(jsonPath("$", hasSize(0)));
	}

	// AC-03 (the message itself is on the Clubs page)

	@Test
	void theListIsEmptyWhenNoClubWasJoined() throws Exception {
		club("Robotics Club");
		myClubs(studentToken).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
	}

	@Test
	void needsSigningIn() throws Exception {
		mvc.perform(get("/api/me/joined-clubs")).andExpect(status().isUnauthorized());
	}

}
