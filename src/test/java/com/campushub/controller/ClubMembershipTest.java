package com.campushub.controller;

import static com.campushub.support.TestTokens.bearer;
import static org.assertj.core.api.Assertions.assertThat;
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

/** COD-18 / US-10: students browse clubs, join them and leave them. */
@SpringBootTest
@AutoConfigureMockMvc
class ClubMembershipTest {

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

	private Club club;

	private User student;

	private String studentToken;

	private String otherStudentToken;

	private String managerToken;

	private String adminToken;

	private String systemAdminToken;

	@BeforeEach
	void setUp() {
		members.deleteAll();
		clubs.deleteAll();
		User admin = user(Role.UNIVERSITY_ADMIN);
		User manager = user(Role.CLUB_MANAGER);
		club = clubs.save(new Club("Robotics Club", "Robots and code", manager, admin.getId(), Instant.now()));
		student = user(Role.STUDENT);
		studentToken = token(student);
		otherStudentToken = token(user(Role.STUDENT));
		managerToken = token(user(Role.CLUB_MANAGER));
		adminToken = token(admin);
		systemAdminToken = token(user(Role.SYSTEM_ADMIN));
	}

	/** A new account each time, so roles changed by one test never leak into another. */
	private User user(Role role) {
		String email = "u-" + UUID.randomUUID() + "@metu.edu.tr";
		return users.save(new User(email, "x", "Deniz Kaya", role, AccountStatus.ACTIVE, Instant.now()));
	}

	private String token(User user) {
		return bearer(tokens.issue(user).value());
	}

	private ResultActions open(Object clubId, String token) throws Exception {
		return mvc.perform(get("/api/clubs/" + clubId).header("Authorization", token));
	}

	private ResultActions join(Object clubId, String token) throws Exception {
		return mvc.perform(post("/api/clubs/" + clubId + "/membership").header("Authorization", token));
	}

	private ResultActions leave(Object clubId, String token) throws Exception {
		return mvc.perform(delete("/api/clubs/" + clubId + "/membership").header("Authorization", token));
	}

	// AC-01

	@Test
	void clubsAreListedAndEachClubPageOpens() throws Exception {
		mvc.perform(get("/api/clubs").header("Authorization", studentToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content[0].name").value("Robotics Club"));

		open(club.getId(), studentToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(club.getId()))
			.andExpect(jsonPath("$.name").value("Robotics Club"))
			.andExpect(jsonPath("$.description").value("Robots and code"))
			.andExpect(jsonPath("$.managerName").value("Deniz Kaya"))
			.andExpect(jsonPath("$.memberCount").value(0))
			.andExpect(jsonPath("$.member").value(false));
	}

	// AC-02

	@Test
	void aStudentJoinsAClub() throws Exception {
		join(club.getId(), studentToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(club.getId()))
			.andExpect(jsonPath("$.member").value(true))
			.andExpect(jsonPath("$.memberCount").value(1));

		assertThat(members.existsByClubIdAndUserId(club.getId(), student.getId())).isTrue();
		open(club.getId(), studentToken).andExpect(jsonPath("$.member").value(true));
		// Another student sees the new member in the count, but is not a member themselves.
		open(club.getId(), otherStudentToken).andExpect(jsonPath("$.member").value(false))
			.andExpect(jsonPath("$.memberCount").value(1));
	}

	@Test
	void aStudentCannotJoinTheSameClubTwice() throws Exception {
		join(club.getId(), studentToken).andExpect(status().isOk());
		join(club.getId(), studentToken).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ALREADY_JOINED"))
			.andExpect(jsonPath("$.detail").value("You are already a member of this club."));
		assertThat(members.countByClubId(club.getId())).isEqualTo(1);
	}

	@Test
	void clubManagersAreStudentsTooAndMayJoinClubs() throws Exception {
		join(club.getId(), managerToken).andExpect(status().isOk()).andExpect(jsonPath("$.member").value(true));
	}

	@Test
	void adminsDoNotJoinClubs() throws Exception {
		for (String token : new String[] { adminToken, systemAdminToken }) {
			join(club.getId(), token).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("FORBIDDEN"));
			leave(club.getId(), token).andExpect(status().isForbidden());
		}
		assertThat(members.count()).isZero();
	}

	// AC-03

	@Test
	void aStudentLeavesAClub() throws Exception {
		join(club.getId(), studentToken);
		join(club.getId(), otherStudentToken);

		leave(club.getId(), studentToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.member").value(false))
			.andExpect(jsonPath("$.memberCount").value(1));

		assertThat(members.existsByClubIdAndUserId(club.getId(), student.getId())).isFalse();
		// Leaving again (or a club one never joined) is harmless.
		leave(club.getId(), studentToken).andExpect(status().isOk()).andExpect(jsonPath("$.member").value(false));
		// After leaving, the student can join again.
		join(club.getId(), studentToken).andExpect(status().isOk()).andExpect(jsonPath("$.member").value(true));
	}

	@Test
	void unknownOrNonNumericClubsAreNotFound() throws Exception {
		for (String id : new String[] { "999999", "abc" }) {
			open(id, studentToken).andExpect(status().isNotFound());
			join(id, studentToken).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
			leave(id, studentToken).andExpect(status().isNotFound());
		}
	}

	@Test
	void deletingAClubRemovesItsMembers() throws Exception {
		join(club.getId(), studentToken);
		mvc.perform(delete("/api/clubs/" + club.getId()).header("Authorization", adminToken))
			.andExpect(status().isNoContent());
		assertThat(members.count()).isZero();
	}

	@Test
	void needsSigningIn() throws Exception {
		mvc.perform(get("/api/clubs/" + club.getId())).andExpect(status().isUnauthorized());
		mvc.perform(post("/api/clubs/" + club.getId() + "/membership")).andExpect(status().isUnauthorized());
		mvc.perform(delete("/api/clubs/" + club.getId() + "/membership")).andExpect(status().isUnauthorized());
	}

}
