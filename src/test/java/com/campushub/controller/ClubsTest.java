package com.campushub.controller;

import static com.campushub.support.TestTokens.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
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
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.repository.ClubRepository;
import com.campushub.repository.UserRepository;
import com.campushub.service.AccessTokenService;

/** COD-119 / US-23: POST /api/clubs (University Admins only) and GET /api/clubs. */
@SpringBootTest
@AutoConfigureMockMvc
class ClubsTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private ClubRepository clubs;

	@Autowired
	private UserRepository users;

	@Autowired
	private AccessTokenService tokens;

	private String adminToken;

	private String studentToken;

	@BeforeEach
	void setUp() {
		clubs.deleteAll();
		adminToken = bearer(tokens.issue(user(Role.UNIVERSITY_ADMIN, AccountStatus.ACTIVE)).value());
		studentToken = bearer(tokens.issue(user(Role.STUDENT, AccountStatus.ACTIVE)).value());
	}

	/** A new account each time, so roles changed by one test never leak into another. */
	private User user(Role role, AccountStatus status) {
		String email = "u-" + UUID.randomUUID() + "@metu.edu.tr";
		return users.save(new User(email, "x", "Mert Aydın", role, status, Instant.now()));
	}

	private ResultActions create(String name, String managerEmail, String token) throws Exception {
		String body = """
				{"name": " %s ", "description": " Robots and code ", "managerEmail": " %s "}"""
			.formatted(name, managerEmail.toUpperCase());
		return mvc.perform(post("/api/clubs").header("Authorization", token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	@Test
	void adminCreatesAClubAndTheStudentBecomesItsClubManager() throws Exception {
		User student = user(Role.STUDENT, AccountStatus.ACTIVE);

		create("Robotics Club", student.getEmail(), adminToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.id").isNumber())
			.andExpect(jsonPath("$.name").value("Robotics Club"))
			.andExpect(jsonPath("$.description").value("Robots and code"))
			.andExpect(jsonPath("$.managerName").value("Mert Aydın"));

		assertThat(users.findById(student.getId()).orElseThrow().getRole()).isEqualTo(Role.CLUB_MANAGER);
		// AC-04: the new club is in the club list.
		mvc.perform(get("/api/clubs").header("Authorization", studentToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content", hasSize(1)))
			.andExpect(jsonPath("$.content[0].name").value("Robotics Club"))
			.andExpect(jsonPath("$.totalElements").value(1));
	}

	@Test
	void onlyAUniversityAdminCanCreateAClub() throws Exception {
		User student = user(Role.STUDENT, AccountStatus.ACTIVE);
		create("Robotics Club", student.getEmail(), studentToken).andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		String managerToken = bearer(tokens.issue(user(Role.CLUB_MANAGER, AccountStatus.ACTIVE)).value());
		create("Robotics Club", student.getEmail(), managerToken).andExpect(status().isForbidden());
		mvc.perform(post("/api/clubs").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isUnauthorized());

		assertThat(clubs.count()).isZero();
		assertThat(users.findById(student.getId()).orElseThrow().getRole()).isEqualTo(Role.STUDENT);
	}

	@Test
	void nameDescriptionAndManagerAreRequired() throws Exception {
		mvc.perform(post("/api/clubs").header("Authorization", adminToken)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"name": " ", "description": "", "managerEmail": ""}"""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.fieldErrors.name").value("Club name is required."))
			.andExpect(jsonPath("$.fieldErrors.description").value("Description is required."))
			.andExpect(jsonPath("$.fieldErrors.managerEmail").value("Club Manager's e-mail is required."));
	}

	@Test
	void theManagerMustBeAnActiveStudentWithoutAClub() throws Exception {
		create("A", "nobody@metu.edu.tr", adminToken).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors.managerEmail")
				.value("No CampusHub account uses this e-mail. The student must sign up first."));
		create("A", user(Role.STUDENT, AccountStatus.PENDING_VERIFICATION).getEmail(), adminToken)
			.andExpect(jsonPath("$.fieldErrors.managerEmail").value("This student has not verified their e-mail yet."));
		create("A", user(Role.CLUB_MANAGER, AccountStatus.ACTIVE).getEmail(), adminToken)
			.andExpect(jsonPath("$.fieldErrors.managerEmail").value("This student already manages a club."));
		create("A", user(Role.UNIVERSITY_ADMIN, AccountStatus.ACTIVE).getEmail(), adminToken)
			.andExpect(jsonPath("$.fieldErrors.managerEmail").value("Only a student can be a Club Manager."));
		assertThat(clubs.count()).isZero();
	}

	@Test
	void clubNamesAreUniqueIgnoringCase() throws Exception {
		create("Robotics Club", user(Role.STUDENT, AccountStatus.ACTIVE).getEmail(), adminToken)
			.andExpect(status().isOk());
		User second = user(Role.STUDENT, AccountStatus.ACTIVE);
		create("ROBOTICS club", second.getEmail(), adminToken).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("CLUB_NAME_TAKEN"))
			.andExpect(jsonPath("$.fieldErrors.name").value("A club with this name already exists."));
		assertThat(users.findById(second.getId()).orElseThrow().getRole()).isEqualTo(Role.STUDENT);
	}

	@Test
	void adminSearchesVerifiedStudentsWithoutAClubByNameOrEmail() throws Exception {
		String tag = UUID.randomUUID().toString().substring(0, 8);
		User ece = users.save(new User("ece." + tag + "@metu.edu.tr", "x", "Ece Kaya " + tag, Role.STUDENT,
				AccountStatus.ACTIVE, Instant.now()));
		users.save(new User("pending." + tag + "@metu.edu.tr", "x", "Pending " + tag, Role.STUDENT,
				AccountStatus.PENDING_VERIFICATION, Instant.now()));
		users.save(new User("manager." + tag + "@metu.edu.tr", "x", "Manager " + tag, Role.CLUB_MANAGER,
				AccountStatus.ACTIVE, Instant.now()));

		// By e-mail, by name (any letter case): only the verified student without a club.
		mvc.perform(get("/api/clubs/manager-candidates").param("q", tag).header("Authorization", adminToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].id").value(ece.getId()))
			.andExpect(jsonPath("$[0].fullName").value("Ece Kaya " + tag))
			.andExpect(jsonPath("$[0].email").value(ece.getEmail()));
		mvc.perform(get("/api/clubs/manager-candidates").param("q", "ECE KAYA " + tag.toUpperCase())
			.header("Authorization", adminToken)).andExpect(jsonPath("$", hasSize(1)));

		mvc.perform(get("/api/clubs/manager-candidates").param("q", tag).header("Authorization", studentToken))
			.andExpect(status().isForbidden());
	}

	@Test
	void aClubManagerSeesTheirClubsOnTheirProfile() throws Exception {
		User student = user(Role.STUDENT, AccountStatus.ACTIVE);
		create("Robotics Club", student.getEmail(), adminToken).andExpect(status().isOk());
		String managerToken = bearer(tokens.issue(users.findById(student.getId()).orElseThrow()).value());

		mvc.perform(get("/api/me/clubs").header("Authorization", managerToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].name").value("Robotics Club"))
			.andExpect(jsonPath("$[0].managerName").value("Mert Aydın"));
		mvc.perform(get("/api/me/clubs").header("Authorization", studentToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(0)));
	}

	private ResultActions changeManager(long clubId, String managerEmail, String token) throws Exception {
		return mvc.perform(put("/api/clubs/" + clubId + "/manager").header("Authorization", token)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"managerEmail\": \"%s\"}".formatted(managerEmail)));
	}

	@Test
	void adminChangesTheClubManagerAndTheClubMovesToTheNewStudentsProfile() throws Exception {
		User first = user(Role.STUDENT, AccountStatus.ACTIVE);
		create("Robotics Club", first.getEmail(), adminToken).andExpect(status().isOk());
		long clubId = clubs.findAll().get(0).getId();
		User second = users.save(new User("next-" + UUID.randomUUID() + "@metu.edu.tr", "x", "Ece Kaya", Role.STUDENT,
				AccountStatus.ACTIVE, Instant.now()));

		changeManager(clubId, second.getEmail(), adminToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(clubId))
			.andExpect(jsonPath("$.managerName").value("Ece Kaya"));

		assertThat(users.findById(first.getId()).orElseThrow().getRole()).isEqualTo(Role.STUDENT);
		assertThat(users.findById(second.getId()).orElseThrow().getRole()).isEqualTo(Role.CLUB_MANAGER);
		String firstToken = bearer(tokens.issue(users.findById(first.getId()).orElseThrow()).value());
		String secondToken = bearer(tokens.issue(users.findById(second.getId()).orElseThrow()).value());
		mvc.perform(get("/api/me/clubs").header("Authorization", firstToken)).andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(get("/api/me/clubs").header("Authorization", secondToken))
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].name").value("Robotics Club"));
		// The previous manager can be picked again, e.g. for another club.
		mvc.perform(get("/api/clubs/" + clubId).header("Authorization", studentToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.managerName").value("Ece Kaya"));
	}

	@Test
	void changingTheManagerFollowsTheSameRules() throws Exception {
		User first = user(Role.STUDENT, AccountStatus.ACTIVE);
		create("Robotics Club", first.getEmail(), adminToken).andExpect(status().isOk());
		long clubId = clubs.findAll().get(0).getId();

		changeManager(clubId, first.getEmail(), adminToken).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors.managerEmail")
				.value("This student is already the Club Manager of this club."));
		changeManager(clubId, user(Role.CLUB_MANAGER, AccountStatus.ACTIVE).getEmail(), adminToken)
			.andExpect(jsonPath("$.fieldErrors.managerEmail").value("This student already manages a club."));
		changeManager(clubId, "nobody@metu.edu.tr", adminToken).andExpect(status().isBadRequest());
		changeManager(clubId, user(Role.STUDENT, AccountStatus.ACTIVE).getEmail(), studentToken)
			.andExpect(status().isForbidden());
		changeManager(999_999, user(Role.STUDENT, AccountStatus.ACTIVE).getEmail(), adminToken)
			.andExpect(status().isNotFound());

		assertThat(users.findById(first.getId()).orElseThrow().getRole()).isEqualTo(Role.CLUB_MANAGER);
	}

	private ResultActions update(long clubId, String name, String token) throws Exception {
		return mvc.perform(put("/api/clubs/" + clubId).header("Authorization", token)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"name\": \" %s \", \"description\": \" New text \"}".formatted(name)));
	}

	@Test
	void adminEditsAClubsNameAndDescription() throws Exception {
		User manager = user(Role.STUDENT, AccountStatus.ACTIVE);
		create("Robotics Club", manager.getEmail(), adminToken).andExpect(status().isOk());
		create("Chess Club", user(Role.STUDENT, AccountStatus.ACTIVE).getEmail(), adminToken).andExpect(status().isOk());
		long id = clubs.findAll().stream().filter((c) -> c.getName().equals("Robotics Club")).findFirst().orElseThrow().getId();

		// Its own name in another letter case is fine; another club's name is not.
		update(id, "ROBOTICS Club", adminToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("ROBOTICS Club"))
			.andExpect(jsonPath("$.description").value("New text"))
			.andExpect(jsonPath("$.managerName").value("Mert Aydın"));
		update(id, "chess club", adminToken).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("CLUB_NAME_TAKEN"));
		update(id, " ", adminToken).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors.name").value("Club name is required."));
		update(id, "Hacked", studentToken).andExpect(status().isForbidden());
		update(999_999, "Other", adminToken).andExpect(status().isNotFound());
	}

	@Test
	void adminDeletesAClubAndItsManagerGoesBackToStudent() throws Exception {
		User manager = user(Role.STUDENT, AccountStatus.ACTIVE);
		create("Robotics Club", manager.getEmail(), adminToken).andExpect(status().isOk());
		long id = clubs.findAll().get(0).getId();

		mvc.perform(delete("/api/clubs/" + id).header("Authorization", studentToken)).andExpect(status().isForbidden());
		mvc.perform(delete("/api/clubs/" + id).header("Authorization", adminToken)).andExpect(status().isNoContent());

		assertThat(clubs.count()).isZero();
		User after = users.findById(manager.getId()).orElseThrow();
		assertThat(after.getRole()).isEqualTo(Role.STUDENT);
		mvc.perform(get("/api/me/clubs").header("Authorization", bearer(tokens.issue(after).value())))
			.andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(delete("/api/clubs/" + id).header("Authorization", adminToken)).andExpect(status().isNotFound());
	}

}
