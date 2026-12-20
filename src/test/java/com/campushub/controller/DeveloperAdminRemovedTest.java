package com.campushub.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.campushub.model.AccountStatus;
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.repository.UserRepository;

/**
 * COD-133 (AC-02): the same account as in {@link DeveloperAdminTest}, after a restart whose list no longer has its
 * address: the next log-in gives the stored role again, and admin-only requests are refused.
 */
@SpringBootTest(properties = "APP_DEVELOPER_ADMIN_EMAILS=someone.else@metu.edu.tr")
@AutoConfigureMockMvc
class DeveloperAdminRemovedTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private UserRepository users;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Test
	void anAddressRemovedFromTheListLosesTheRoleAtTheNextLogIn() throws Exception {
		users.save(new User("dev.admin@metu.edu.tr", passwordEncoder.encode("Demo1234"), "Dev Admin", Role.STUDENT,
				AccountStatus.ACTIVE, Instant.now()));

		String json = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\": \"dev.admin@metu.edu.tr\", \"password\": \"Demo1234\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.user.role").value("STUDENT"))
			.andReturn()
			.getResponse()
			.getContentAsString();
		String token = "Bearer " + com.jayway.jsonpath.JsonPath.read(json, "$.accessToken");

		mvc.perform(get("/api/me").header("Authorization", token)).andExpect(jsonPath("$.role").value("STUDENT"));
		mvc.perform(post("/api/clubs").header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

}
