package com.campushub.controller;

import static com.campushub.support.TestTokens.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.campushub.model.AccountStatus;
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.repository.StudyGroupMemberRepository;
import com.campushub.repository.StudyGroupRepository;
import com.campushub.repository.UserRepository;
import com.campushub.service.AccessTokenService;

/** COD-19: POST /api/study-groups (students), GET /api/study-groups and GET /api/study-groups/{id}. */
@SpringBootTest
@AutoConfigureMockMvc
class StudyGroupsTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private StudyGroupRepository groups;

	@Autowired
	private StudyGroupMemberRepository members;

	@Autowired
	private UserRepository users;

	@Autowired
	private AccessTokenService tokens;

	private User student;

	private String studentToken;

	@BeforeEach
	void setUp() {
		groups.deleteAll();
		student = user(Role.STUDENT, "Ayşe Yılmaz");
		studentToken = token(student);
	}

	private User user(Role role, String name) {
		String email = "u-" + UUID.randomUUID() + "@metu.edu.tr";
		return users.save(new User(email, "x", name, role, AccountStatus.ACTIVE, Instant.now()));
	}

	private String token(User user) {
		return bearer(tokens.issue(user).value());
	}

	private ResultActions create(String name, String token) throws Exception {
		String body = """
				{"name": " %s ", "course": " MATH 119 ", "description": " Weekly problem sessions "}"""
			.formatted(name);
		return mvc.perform(post("/api/study-groups").header("Authorization", token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	private long createdId(String name, String token) throws Exception {
		String json = create(name, token).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		return Long.parseLong(json.replaceAll("(?s).*?\"id\":(\\d+).*", "$1"));
	}

	@Test
	void aStudentCreatesAGroupAndBecomesItsFirstMember() throws Exception {
		create("Calculus buddies", studentToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.id").isNumber())
			.andExpect(jsonPath("$.name").value("Calculus buddies"))
			.andExpect(jsonPath("$.course").value("MATH 119"))
			.andExpect(jsonPath("$.description").value("Weekly problem sessions"))
			.andExpect(jsonPath("$.creatorName").value("Ayşe Yılmaz"))
			.andExpect(jsonPath("$.memberCount").value(1))
			.andExpect(jsonPath("$.members", contains("Ayşe Yılmaz")))
			.andExpect(jsonPath("$.member").value(true));

		// AC-02: the membership is stored, not only in the answer.
		long id = groups.findAll().getFirst().getId();
		assertThat(members.existsByGroupIdAndUserId(id, student.getId())).isTrue();
		assertThat(members.countByGroupId(id)).isEqualTo(1);
	}

	@Test
	void theGroupPageShowsTheGroupToEverySignedInUser() throws Exception {
		long id = createdId("Calculus buddies", studentToken);

		// AC-03: the page the creator lands on.
		mvc.perform(get("/api/study-groups/" + id).header("Authorization", studentToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Calculus buddies"))
			.andExpect(jsonPath("$.members", contains("Ayşe Yılmaz")))
			.andExpect(jsonPath("$.member").value(true));

		String otherToken = token(user(Role.UNIVERSITY_ADMIN, "Zeynep Demir"));
		mvc.perform(get("/api/study-groups/" + id).header("Authorization", otherToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.memberCount").value(1))
			.andExpect(jsonPath("$.member").value(false));
	}

	@Test
	void aClubManagerCanCreateAGroupButAnAdminCannot() throws Exception {
		create("Managers study too", token(user(Role.CLUB_MANAGER, "Mert Aydın"))).andExpect(status().isOk());

		create("Admins do not", token(user(Role.UNIVERSITY_ADMIN, "Zeynep Demir"))).andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		create("System admins neither", token(user(Role.SYSTEM_ADMIN, "Sys Admin"))).andExpect(status().isForbidden());
		mvc.perform(post("/api/study-groups").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isUnauthorized());

		assertThat(groups.count()).isEqualTo(1);
	}

	@Test
	void nameCourseAndDescriptionAreRequired() throws Exception {
		mvc.perform(post("/api/study-groups").header("Authorization", studentToken)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{"name": " ", "course": ""}"""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.fieldErrors.name").value("Group name is required."))
			.andExpect(jsonPath("$.fieldErrors.course").value("Course or topic is required."))
			.andExpect(jsonPath("$.fieldErrors.description").value("Description is required."));
		assertThat(groups.count()).isZero();
	}

	@Test
	void fieldsHaveAMaximumLength() throws Exception {
		String body = """
				{"name": "%s", "course": "%s", "description": "%s"}"""
			.formatted("n".repeat(101), "c".repeat(101), "d".repeat(1001));
		mvc.perform(post("/api/study-groups").header("Authorization", studentToken)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors.name").value("Group name can be at most 100 characters."))
			.andExpect(jsonPath("$.fieldErrors.course").value("Course or topic can be at most 100 characters."))
			.andExpect(jsonPath("$.fieldErrors.description").value("Description can be at most 1000 characters."));
	}

	@Test
	void groupNamesDoNotHaveToBeUnique() throws Exception {
		create("Calculus buddies", studentToken).andExpect(status().isOk());
		create("Calculus buddies", token(user(Role.STUDENT, "Burak Çelik"))).andExpect(status().isOk());
		assertThat(groups.count()).isEqualTo(2);
	}

	@Test
	void unknownGroupIsNotFoundAndSigningInIsNeeded() throws Exception {
		mvc.perform(get("/api/study-groups/999999").header("Authorization", studentToken))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		mvc.perform(get("/api/study-groups/abc").header("Authorization", studentToken))
			.andExpect(status().isNotFound());
		mvc.perform(get("/api/study-groups/1")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/study-groups")).andExpect(status().isUnauthorized());
	}

	@Test
	void theListIsPagedNewestFirstWithMemberCounts() throws Exception {
		create("First", studentToken).andExpect(status().isOk());
		create("Second", studentToken).andExpect(status().isOk());
		create("Third", studentToken).andExpect(status().isOk());

		mvc.perform(get("/api/study-groups?page=0&size=2").header("Authorization", studentToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content", hasSize(2)))
			.andExpect(jsonPath("$.content[0].name").value("Third"))
			.andExpect(jsonPath("$.content[1].name").value("Second"))
			.andExpect(jsonPath("$.content[0].course").value("MATH 119"))
			.andExpect(jsonPath("$.content[0].creatorName").value("Ayşe Yılmaz"))
			.andExpect(jsonPath("$.content[0].memberCount").value(1))
			.andExpect(jsonPath("$.totalElements").value(3))
			.andExpect(jsonPath("$.totalPages").value(2));
		mvc.perform(get("/api/study-groups?page=1&size=2").header("Authorization", studentToken))
			.andExpect(jsonPath("$.content", hasSize(1)))
			.andExpect(jsonPath("$.content[0].name").value("First"));
		mvc.perform(get("/api/study-groups?size=51").header("Authorization", studentToken))
			.andExpect(status().isBadRequest());
	}

}
