package com.campushub.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/** Test tools are off by default (no CAMPUSHUB_TEST_TOOLS_KEY): /api/test/** answers 404, even with a key. */
@SpringBootTest
@AutoConfigureMockMvc
class TestToolsOffTest {

	@Autowired
	private MockMvc mvc;

	@Test
	void offWithoutAKey() throws Exception {
		mvc.perform(get("/api/test/student-accounts").header("X-Test-Key", "anything-0123456789"))
			.andExpect(status().isNotFound());
		mvc.perform(delete("/api/test/student-accounts").header("X-Test-Key", "anything-0123456789"))
			.andExpect(status().isNotFound());
		mvc.perform(delete("/api/test/delete-user-by-email").param("email", "e243543@metu.edu.tr"))
			.andExpect(status().isNotFound());
	}

}
