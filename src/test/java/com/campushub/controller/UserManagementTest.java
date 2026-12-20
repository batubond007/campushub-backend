package com.campushub.controller;

import static com.campushub.support.TestTokens.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import com.campushub.model.AccountStatus;
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.repository.UserRepository;
import com.campushub.service.AccessTokenService;

import jakarta.servlet.http.Cookie;

/**
 * COD-13 / US-05: user and role management (GET /api/users, PUT /api/users/{id}/role and /status). The Developer
 * Admin list is set like on the server (COD-133).
 */
@SpringBootTest(properties = "APP_DEVELOPER_ADMIN_EMAILS=team.dev@metu.edu.tr")
@AutoConfigureMockMvc
class UserManagementTest {

	private static final Pattern REFRESH_VALUE = Pattern.compile("campushub_refresh=([^;]*)");

	private static final String DEVELOPER_EMAIL = "team.dev@metu.edu.tr";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private UserRepository users;

	@Autowired
	private AccessTokenService tokens;

	@Autowired
	private PasswordEncoder passwordEncoder;

	/** Added to every name in a test, so a search for it finds only that test's accounts. */
	private String marker;

	private User admin;

	private String adminToken;

	@BeforeEach
	void setUp() {
		marker = "t" + UUID.randomUUID().toString().substring(0, 8);
		admin = user("Sistem Yöneticisi", Role.SYSTEM_ADMIN, AccountStatus.ACTIVE);
		adminToken = token(admin);
	}

	/** A new account each time (password Demo1234), so changes made by one test never leak into another. */
	private User user(String name, Role role, AccountStatus status) {
		return users.save(new User("u-" + UUID.randomUUID() + "@metu.edu.tr", passwordEncoder.encode("Demo1234"),
				name + " " + marker, role, status, Instant.now()));
	}

	/** The verified account whose e-mail is in APP_DEVELOPER_ADMIN_EMAILS; its stored role is STUDENT. */
	private User developerAdmin() {
		return users.findByEmail(DEVELOPER_EMAIL)
			.orElseGet(() -> users.save(new User(DEVELOPER_EMAIL, passwordEncoder.encode("Demo1234"), "Team Dev",
					Role.STUDENT, AccountStatus.ACTIVE, Instant.now())));
	}

	private String token(User user) {
		return bearer(tokens.issue(user).value());
	}

	private User reload(User user) {
		return users.findById(user.getId()).orElseThrow();
	}

	private ResultActions list(String query, String token) throws Exception {
		return mvc.perform(get("/api/users").param("q", query).header("Authorization", token));
	}

	private ResultActions changeRole(User user, String role, String token) throws Exception {
		return mvc.perform(put("/api/users/" + user.getId() + "/role").header("Authorization", token)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"role\": \"%s\"}".formatted(role)));
	}

	private ResultActions changeStatus(User user, String status, String token) throws Exception {
		return mvc.perform(put("/api/users/" + user.getId() + "/status").header("Authorization", token)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"status\": \"%s\"}".formatted(status)));
	}

	private MvcResult login(String email) throws Exception {
		return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\": \"%s\", \"password\": \"Demo1234\"}".formatted(email))).andReturn();
	}

	private static Cookie refreshCookie(MvcResult result) {
		Matcher matcher = REFRESH_VALUE.matcher(result.getResponse().getHeader(HttpHeaders.SET_COOKIE));
		assertThat(matcher.find()).isTrue();
		return new Cookie("campushub_refresh", matcher.group(1));
	}

	private MvcResult refresh(Cookie cookie) throws Exception {
		return mvc.perform(post("/api/auth/refresh").cookie(cookie)).andReturn();
	}

	@Test
	void aSystemAdminFindsUsersByNameOrEmailAToZ() throws Exception {
		User zeynep = user("Zeynep Demir", Role.UNIVERSITY_ADMIN, AccountStatus.ACTIVE);
		User ayse = user("Ayşe Yılmaz", Role.STUDENT, AccountStatus.ACTIVE);
		user("Burak Çelik", Role.STUDENT, AccountStatus.PENDING_VERIFICATION);

		// Any letter case; the admin's own account is listed too.
		list(marker.toUpperCase(), adminToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.content", hasSize(4)))
			.andExpect(jsonPath("$.totalElements").value(4))
			.andExpect(jsonPath("$.content[0].id").value(ayse.getId()))
			.andExpect(jsonPath("$.content[0].fullName").value("Ayşe Yılmaz " + marker))
			.andExpect(jsonPath("$.content[0].email").value(ayse.getEmail()))
			.andExpect(jsonPath("$.content[0].role").value("STUDENT"))
			.andExpect(jsonPath("$.content[0].status").value("ACTIVE"))
			.andExpect(jsonPath("$.content[0].developerAdmin").value(false))
			.andExpect(jsonPath("$.content[1].status").value("PENDING_VERIFICATION"))
			.andExpect(jsonPath("$.content[2].id").value(admin.getId()))
			.andExpect(jsonPath("$.content[3].role").value("UNIVERSITY_ADMIN"));

		// By e-mail, and page by page.
		list(zeynep.getEmail().substring(2, 20), adminToken).andExpect(jsonPath("$.content", hasSize(1)))
			.andExpect(jsonPath("$.content[0].id").value(zeynep.getId()));
		mvc.perform(get("/api/users").param("q", marker).param("size", "3").header("Authorization", adminToken))
			.andExpect(jsonPath("$.content", hasSize(3)))
			.andExpect(jsonPath("$.totalPages").value(2));
		mvc.perform(get("/api/users").param("size", "0").header("Authorization", adminToken))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors.size").value("size must be a whole number from 1 to 50."));
	}

	@Test
	void onlySystemAdminsAndDeveloperAdminsCanManageUsers() throws Exception {
		User target = user("Mert Aydın", Role.STUDENT, AccountStatus.ACTIVE);
		for (Role role : new Role[] { Role.STUDENT, Role.CLUB_MANAGER, Role.UNIVERSITY_ADMIN }) {
			String token = token(user("Someone", role, AccountStatus.ACTIVE));
			list("", token).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
			changeRole(target, "UNIVERSITY_ADMIN", token).andExpect(status().isForbidden());
			changeStatus(target, "DISABLED", token).andExpect(status().isForbidden());
		}
		mvc.perform(get("/api/users")).andExpect(status().isUnauthorized());
		assertThat(reload(target).getRole()).isEqualTo(Role.STUDENT);
		assertThat(reload(target).getStatus()).isEqualTo(AccountStatus.ACTIVE);

		// AC-05 / AC-06: a Developer Admin can do here everything a System Admin can.
		String developerToken = token(developerAdmin());
		list(marker, developerToken).andExpect(status().isOk());
		changeRole(target, "UNIVERSITY_ADMIN", developerToken).andExpect(status().isOk());
		changeStatus(target, "DISABLED", developerToken).andExpect(status().isOk());
		assertThat(reload(target).getRole()).isEqualTo(Role.UNIVERSITY_ADMIN);
		assertThat(reload(target).getStatus()).isEqualTo(AccountStatus.DISABLED);
	}

	@Test
	void aSystemAdminGivesStudentUniversityAdminOrSystemAdmin() throws Exception {
		User user = user("Ayşe Yılmaz", Role.STUDENT, AccountStatus.ACTIVE);

		changeRole(user, "UNIVERSITY_ADMIN", adminToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(user.getId()))
			.andExpect(jsonPath("$.role").value("UNIVERSITY_ADMIN"));
		assertThat(reload(user).getRole()).isEqualTo(Role.UNIVERSITY_ADMIN);
		// The new role is in the user's next access token.
		mvc.perform(get("/api/me").header("Authorization", token(reload(user))))
			.andExpect(jsonPath("$.role").value("UNIVERSITY_ADMIN"));

		changeRole(user, "SYSTEM_ADMIN", adminToken).andExpect(jsonPath("$.role").value("SYSTEM_ADMIN"));
		changeRole(user, "STUDENT", adminToken).andExpect(jsonPath("$.role").value("STUDENT"));
		assertThat(reload(user).getRole()).isEqualTo(Role.STUDENT);
	}

	@Test
	void clubManagerAndDeveloperAdminCannotBeGivenHere() throws Exception {
		User user = user("Mert Aydın", Role.STUDENT, AccountStatus.ACTIVE);

		changeRole(user, "CLUB_MANAGER", adminToken).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.fieldErrors.role").value(
					"The Club Manager role is given on the club pages, when a University Admin assigns a club's manager."));
		changeRole(user, "DEVELOPER_ADMIN", adminToken).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors.role")
				.value("The Developer Admin role comes from the server configuration and cannot be given here."));
		changeRole(user, "KING", adminToken).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		mvc.perform(put("/api/users/" + user.getId() + "/role").header("Authorization", adminToken)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors.role").value("Role is required."));
		assertThat(reload(user).getRole()).isEqualTo(Role.STUDENT);
	}

	@Test
	void aClubManagersRoleIsChangedOnTheClubPages() throws Exception {
		User manager = user("Can Öztürk", Role.CLUB_MANAGER, AccountStatus.ACTIVE);

		changeRole(manager, "STUDENT", adminToken).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("USER_MANAGES_CLUB"))
			.andExpect(jsonPath("$.detail")
				.value("This user manages a club. A University Admin must give the club another Club Manager first."));
		assertThat(reload(manager).getRole()).isEqualTo(Role.CLUB_MANAGER);
	}

	@Test
	void nobodyChangesTheirOwnAccountOrADeveloperAdmins() throws Exception {
		changeRole(admin, "STUDENT", adminToken).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("CANNOT_CHANGE_OWN_ACCOUNT"));
		changeStatus(admin, "DISABLED", adminToken).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("CANNOT_CHANGE_OWN_ACCOUNT"));
		assertThat(reload(admin).getRole()).isEqualTo(Role.SYSTEM_ADMIN);
		assertThat(reload(admin).getStatus()).isEqualTo(AccountStatus.ACTIVE);

		User developer = developerAdmin();
		list("team.dev@", adminToken).andExpect(jsonPath("$.content", hasSize(1)))
			.andExpect(jsonPath("$.content[0].developerAdmin").value(true));
		changeRole(developer, "UNIVERSITY_ADMIN", adminToken).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("DEVELOPER_ADMIN_ACCOUNT"));
		changeStatus(developer, "DISABLED", adminToken).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("DEVELOPER_ADMIN_ACCOUNT"));
		assertThat(reload(developer).getRole()).isEqualTo(Role.STUDENT);
		assertThat(reload(developer).getStatus()).isEqualTo(AccountStatus.ACTIVE);
	}

	@Test
	void unverifiedAccountsAreLeftAlone() throws Exception {
		User pending = user("Burak Çelik", Role.STUDENT, AccountStatus.PENDING_VERIFICATION);

		changeRole(pending, "UNIVERSITY_ADMIN", adminToken).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ACCOUNT_NOT_VERIFIED"));
		// Enabling it would skip the e-mail verification.
		changeStatus(pending, "ACTIVE", adminToken).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ACCOUNT_NOT_VERIFIED"));
		changeStatus(user("Ayşe Yılmaz", Role.STUDENT, AccountStatus.ACTIVE), "PENDING_VERIFICATION", adminToken)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors.status").value("Status must be ACTIVE or DISABLED."));
		assertThat(reload(pending).getRole()).isEqualTo(Role.STUDENT);
		assertThat(reload(pending).getStatus()).isEqualTo(AccountStatus.PENDING_VERIFICATION);
	}

	@Test
	void aDisabledUserCannotLogInUntilEnabledAgain() throws Exception {
		User user = user("Zeynep Demir", Role.STUDENT, AccountStatus.ACTIVE);
		Cookie oldSession = refreshCookie(login(user.getEmail()));

		changeStatus(user, "DISABLED", adminToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("DISABLED"));
		MvcResult refused = login(user.getEmail());
		assertThat(refused.getResponse().getStatus()).isEqualTo(403);
		assertThat(refused.getResponse().getContentAsString()).contains("\"code\":\"ACCOUNT_DISABLED\"");

		changeStatus(user, "ACTIVE", adminToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("ACTIVE"));
		assertThat(login(user.getEmail()).getResponse().getStatus()).isEqualTo(200);
		// Disabling ended every session: the old refresh token does not come back with the account.
		assertThat(refresh(oldSession).getResponse().getStatus()).isEqualTo(401);
	}

	@Test
	void unknownUsersAreNotFound() throws Exception {
		mvc.perform(put("/api/users/999999999/status").header("Authorization", adminToken)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"status\": \"DISABLED\"}"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NOT_FOUND"))
			.andExpect(jsonPath("$.detail").value("This user could not be found."));
		mvc.perform(put("/api/users/abc/role").header("Authorization", adminToken)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"role\": \"STUDENT\"}"))
			.andExpect(status().isNotFound());
	}

}
