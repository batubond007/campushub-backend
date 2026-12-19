package com.campushub.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campushub.dto.DeleteAccountsResult;
import com.campushub.dto.DeleteAccountsResult.Skipped;
import com.campushub.dto.TestAccount;
import com.campushub.exception.ApiException;
import com.campushub.exception.ErrorCode;
import com.campushub.exception.Problems;
import com.campushub.model.Club;
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.repository.ClubRepository;
import com.campushub.repository.EventRepository;
import com.campushub.repository.UserRepository;
import com.campushub.util.Emails;

/**
 * Test tools: deletes test accounts so nobody has to edit the database by hand. Deleting an account also removes
 * its sessions, verification code and event participations (ON DELETE CASCADE).
 * <p>
 * Never deleted: University Admin and System Admin accounts, and accounts that a club or an event still points to
 * (a Club Manager: change the club's manager first).
 */
@Service
public class TestToolsService {

	private static final Logger log = LoggerFactory.getLogger(TestToolsService.class);

	private final UserRepository users;

	private final ClubRepository clubs;

	private final EventRepository events;

	public TestToolsService(UserRepository users, ClubRepository clubs, EventRepository events) {
		this.users = users;
		this.clubs = clubs;
		this.events = events;
	}

	/** Accounts with a student-number address ("e" and six digits, e.g. e123456@metu.edu.tr), oldest first. */
	@Transactional(readOnly = true)
	public List<TestAccount> studentNumberAccounts() {
		return studentNumberUsers().stream().map((user) -> TestAccount.of(user, managedClubs(user))).toList();
	}

	/**
	 * Deletes one account.
	 *
	 * @throws ApiException NOT_FOUND when there is no account with this e-mail,
	 * VALIDATION_FAILED when it may not be deleted (an admin, or it manages a club)
	 */
	@Transactional
	public DeleteAccountsResult deleteByEmail(String email) {
		String normalized = Emails.normalize(email);
		User user = users.findByEmail(normalized)
			.orElseThrow(() -> Problems.notFound("There is no account with this e-mail address."));
		Optional<String> reason = whyKept(user);
		if (reason.isPresent()) {
			throw new ApiException(ErrorCode.VALIDATION_FAILED,
					reason.get());
		}
		delete(user);
		return new DeleteAccountsResult(List.of(user.getEmail()), List.of());
	}

	/** Deletes every student-number account that may be deleted; the others are listed with the reason. */
	@Transactional
	public DeleteAccountsResult deleteStudentNumberAccounts() {
		List<String> deleted = new ArrayList<>();
		List<Skipped> skipped = new ArrayList<>();
		for (User user : studentNumberUsers()) {
			Optional<String> reason = whyKept(user);
			if (reason.isPresent()) {
				skipped.add(new Skipped(user.getEmail(), reason.get()));
			}
			else {
				delete(user);
				deleted.add(user.getEmail());
			}
		}
		return new DeleteAccountsResult(deleted, skipped);
	}

	private List<User> studentNumberUsers() {
		return users.findAll()
			.stream()
			.filter((user) -> Emails.isStudentNumberAddress(user.getEmail()))
			.sorted((a, b) -> Long.compare(a.getId(), b.getId()))
			.toList();
	}

	private List<String> managedClubs(User user) {
		return clubs.findByManagerIdOrderByNameAsc(user.getId()).stream().map(Club::getName).toList();
	}

	private Optional<String> whyKept(User user) {
		if (user.getRole() == Role.UNIVERSITY_ADMIN || user.getRole() == Role.SYSTEM_ADMIN) {
			return Optional.of("Admin accounts are never deleted by the test tools.");
		}
		List<String> managed = managedClubs(user);
		if (!managed.isEmpty()) {
			return Optional.of("Manages " + String.join(", ", managed)
					+ ". Change the club's manager (or delete the club) first.");
		}
		if (events.existsByCreatedBy(user.getId())) {
			return Optional.of("Created events. Delete those events first.");
		}
		return Optional.empty();
	}

	private void delete(User user) {
		users.delete(user);
		users.flush();
		log.warn("Test tools: deleted account {} (id {}, {})", user.getEmail(), user.getId(), user.getRole());
	}

}
