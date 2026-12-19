package com.campushub.controller;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.campushub.config.CampushubProperties;
import com.campushub.dto.DeleteAccountsResult;
import com.campushub.dto.TestAccount;
import com.campushub.exception.Problems;
import com.campushub.service.TestToolsService;

/**
 * {@code /api/test}: deletes test accounts (e.g. from Postman) without editing the database by hand.
 * <p>
 * Off unless {@code CAMPUSHUB_TEST_TOOLS_KEY} is set: then every endpoint here answers 404, as if it did not exist.
 * When on, each request must send that key in the {@code X-Test-Key} header (403 FORBIDDEN otherwise); no log-in is
 * needed. See README "Test tools".
 */
@RestController
@RequestMapping("/api/test")
public class TestToolsController {

	static final String KEY_HEADER = "X-Test-Key";

	private final TestToolsService testTools;

	private final CampushubProperties.TestTools settings;

	public TestToolsController(TestToolsService testTools, CampushubProperties properties) {
		this.testTools = testTools;
		this.settings = properties.testTools();
	}

	/** Lists the student-number accounts ("e" and six digits), so you can check them before deleting. */
	@GetMapping("/student-accounts")
	public List<TestAccount> studentAccounts(@RequestHeader(name = KEY_HEADER, required = false) String key) {
		checkKey(key);
		return testTools.studentNumberAccounts();
	}

	/** Deletes every student-number account, except Club Managers (listed under {@code skipped} with the reason). */
	@DeleteMapping("/student-accounts")
	public DeleteAccountsResult deleteStudentAccounts(@RequestHeader(name = KEY_HEADER, required = false) String key) {
		checkKey(key);
		return testTools.deleteStudentNumberAccounts();
	}

	/**
	 * Deletes one account. 404 NOT_FOUND when there is none with this e-mail; 400 VALIDATION_FAILED for an admin or a
	 * Club Manager.
	 */
	@DeleteMapping("/delete-user-by-email")
	public DeleteAccountsResult deleteUserByEmail(@RequestHeader(name = KEY_HEADER, required = false) String key,
			@RequestParam String email) {
		checkKey(key);
		return testTools.deleteByEmail(email);
	}

	private void checkKey(String key) {
		if (!settings.enabled()) {
			throw Problems.notFound("Not found.");
		}
		// Constant-time comparison, so the key cannot be guessed from response times.
		if (key == null || !MessageDigest.isEqual(key.getBytes(StandardCharsets.UTF_8),
				settings.key().getBytes(StandardCharsets.UTF_8))) {
			throw Problems.forbidden();
		}
	}

}
