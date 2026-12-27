package com.campushub.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campushub.dto.ChangeManagerRequest;
import com.campushub.dto.ClubDetail;
import com.campushub.dto.ClubSummary;
import com.campushub.dto.CreateClubRequest;
import com.campushub.dto.ManagerCandidate;
import com.campushub.dto.PageResponse;
import com.campushub.dto.UpdateClubRequest;
import com.campushub.exception.ApiException;
import com.campushub.exception.ErrorCode;
import com.campushub.exception.Problems;
import com.campushub.model.AccountStatus;
import com.campushub.model.Club;
import com.campushub.model.ClubMember;
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.repository.ClubMemberRepository;
import com.campushub.repository.ClubRepository;
import com.campushub.repository.UserRepository;
import com.campushub.security.DeveloperAdmins;
import com.campushub.util.Emails;

@Service
public class ClubService {

	/** How many students the Club Manager search shows at most. */
	static final int MAX_CANDIDATES = 10;

	private static final Sort BY_NAME = Sort.by("name").ascending().and(Sort.by("id").ascending());

	private final ClubRepository clubs;

	private final UserRepository users;

	private final Clock clock;

	private final DeveloperAdmins developerAdmins;

	private final ClubMemberRepository members;

	public ClubService(ClubRepository clubs, UserRepository users, Clock clock, DeveloperAdmins developerAdmins,
			ClubMemberRepository members) {
		this.clubs = clubs;
		this.users = users;
		this.clock = clock;
		this.developerAdmins = developerAdmins;
		this.members = members;
	}

	/** Every club, A to Z. A page past the end has no content (not an error). */
	@Transactional(readOnly = true)
	public PageResponse<ClubSummary> list(int page, int size) {
		return PageResponse.of(clubs.findAllBy(PageRequest.of(page, size, BY_NAME)), ClubSummary::of);
	}

	/**
	 * COD-119: the students a University Admin can assign as Club Manager: verified students (role STUDENT, so not
	 * already managing a club) whose name or e-mail contains {@code text}, at most {@link #MAX_CANDIDATES}.
	 */
	@Transactional(readOnly = true)
	@PreAuthorize("hasRole('UNIVERSITY_ADMIN')")
	public List<ManagerCandidate> managerCandidates(String text) {
		String needle = (text == null) ? "" : text.trim().toLowerCase(Locale.ROOT);
		return users.search(Role.STUDENT, AccountStatus.ACTIVE, needle, PageRequest.of(0, MAX_CANDIDATES))
			.stream()
			.map(ManagerCandidate::of)
			.toList();
	}

	/** The clubs the signed-in user manages, for their profile page (empty for everyone who manages none). */
	@Transactional(readOnly = true)
	public List<ClubSummary> managedBy(long userId) {
		return clubs.findByManagerIdOrderByNameAsc(userId).stream().map(ClubSummary::of).toList();
	}

	/** COD-158 / US-27: the clubs the signed-in user has joined, A to Z ("My clubs"; empty when there are none). */
	@Transactional(readOnly = true)
	public List<ClubSummary> joinedBy(long userId) {
		return clubs.findJoinedBy(userId).stream().map(ClubSummary::of).toList();
	}

	/**
	 * COD-119 / US-23: a University Admin creates a club and assigns a registered, verified student as its Club
	 * Manager; the student's role becomes CLUB_MANAGER (it shows in their next access token, at the latest after
	 * 15 minutes or on their next log-in). The role is also checked per URL in SecurityConfig.
	 *
	 * @throws ApiException CLUB_NAME_TAKEN (409) when another club has this name (ignoring case, see Club#key),
	 * VALIDATION_FAILED with {@code fieldErrors.managerEmail} when the e-mail is not an active student's
	 */
	@Transactional
	@PreAuthorize("hasRole('UNIVERSITY_ADMIN')")
	public ClubSummary create(long adminId, CreateClubRequest request) {
		String name = request.name().trim();
		if (clubs.existsByNameKey(Club.key(name))) {
			throw nameTaken();
		}
		User manager = clubManager(Emails.normalize(request.managerEmail()));
		manager.setRole(Role.CLUB_MANAGER);
		Club club = clubs.save(new Club(name, request.description().trim(), manager, adminId, clock.instant()));
		return ClubSummary.of(club);
	}

	/**
	 * One club's page (also used by the Change Club Manager page); every signed-in user. COD-18: with the number of
	 * members and whether the signed-in user is one of them.
	 *
	 * @throws ApiException NOT_FOUND when there is no such club
	 */
	@Transactional(readOnly = true)
	public ClubDetail get(long id, long userId) {
		return detailOf(clubs.findById(id).orElseThrow(ClubService::notFound), userId);
	}

	/**
	 * COD-18 / US-10: a student joins a club to follow its activities. Students and Club Managers may join; the
	 * role is also checked by {@code @PreAuthorize}, so University Admins and System Admins get 403.
	 *
	 * @throws ApiException NOT_FOUND when there is no such club, ALREADY_JOINED (409) when this student is already
	 * a member (AC-02)
	 */
	@Transactional
	@PreAuthorize("hasAnyRole('STUDENT', 'CLUB_MANAGER')")
	public ClubDetail join(long userId, long id) {
		Instant now = clock.instant();
		Club club = clubs.findById(id).orElseThrow(ClubService::notFound);
		if (members.existsByClubIdAndUserId(id, userId)) {
			throw alreadyMember();
		}
		try {
			members.saveAndFlush(new ClubMember(id, userId, now));
		}
		catch (DataIntegrityViolationException ex) {
			// Two clicks at the same moment: the unique key lets only one of them in.
			throw alreadyMember();
		}
		return detailOf(club, userId);
	}

	/**
	 * COD-18 / AC-03: a student leaves a club. Leaving a club one has not joined changes nothing (so a repeated
	 * click is harmless).
	 *
	 * @throws ApiException NOT_FOUND when there is no such club
	 */
	@Transactional
	@PreAuthorize("hasAnyRole('STUDENT', 'CLUB_MANAGER')")
	public ClubDetail leave(long userId, long id) {
		Club club = clubs.findById(id).orElseThrow(ClubService::notFound);
		members.deleteByClubIdAndUserId(id, userId);
		return detailOf(club, userId);
	}

	/**
	 * COD-119: a University Admin gives the club a new Club Manager. The new student becomes CLUB_MANAGER and the
	 * previous manager goes back to STUDENT (a student manages at most one club), so the club also disappears from
	 * the previous manager's profile. Both role changes show in their next access token.
	 *
	 * @throws ApiException NOT_FOUND when there is no such club, VALIDATION_FAILED with
	 * {@code fieldErrors.managerEmail} when the e-mail is the current manager's or not an active student's
	 */
	@Transactional
	@PreAuthorize("hasRole('UNIVERSITY_ADMIN')")
	public ClubSummary changeManager(long id, ChangeManagerRequest request) {
		Club club = clubs.findById(id).orElseThrow(ClubService::notFound);
		User previous = club.getManager();
		String email = Emails.normalize(request.managerEmail());
		if (previous.getEmail().equals(email)) {
			throw managerProblem("This student is already the Club Manager of this club.");
		}
		User next = clubManager(email);
		previous.setRole(Role.STUDENT);
		next.setRole(Role.CLUB_MANAGER);
		club.setManager(next);
		return ClubSummary.of(clubs.save(club));
	}

	/**
	 * COD-119 / COD-16 (US-08 AC-01): a University Admin, or the club's own Club Manager, edits the club's name and
	 * description (the Club Manager stays). The manager of another club gets 403 like everyone else.
	 *
	 * @throws ApiException NOT_FOUND when there is no such club, FORBIDDEN when a Club Manager edits a club they do
	 * not manage, CLUB_NAME_TAKEN (409) when another club has this name (ignoring case)
	 */
	@Transactional
	@PreAuthorize("hasAnyRole('UNIVERSITY_ADMIN', 'CLUB_MANAGER')")
	public ClubSummary update(long userId, long id, UpdateClubRequest request) {
		Club club = clubs.findById(id).orElseThrow(ClubService::notFound);
		// The role is read from the database, not the access token: a manager who has just been replaced keeps
		// CLUB_MANAGER in their token for up to 15 minutes, but no longer manages this club.
		// COD-133: a Developer Admin may edit every club.
		boolean admin = users.findById(userId)
			.map((user) -> user.getRole() == Role.UNIVERSITY_ADMIN || developerAdmins.isDeveloperAdmin(user))
			.orElse(false);
		if (!admin && !club.isManagedBy(userId)) {
			throw Problems.forbidden();
		}
		String name = request.name().trim();
		if (clubs.existsByNameKeyAndIdNot(Club.key(name), id)) {
			throw nameTaken();
		}
		club.update(name, request.description().trim());
		return ClubSummary.of(clubs.save(club));
	}

	/**
	 * COD-119: a University Admin deletes a club. It leaves the club list and its manager's profile, and the manager
	 * goes back to STUDENT (a student manages at most one club).
	 *
	 * @throws ApiException NOT_FOUND when there is no such club
	 */
	@Transactional
	@PreAuthorize("hasRole('UNIVERSITY_ADMIN')")
	public void delete(long id) {
		Club club = clubs.findById(id).orElseThrow(ClubService::notFound);
		club.getManager().setRole(Role.STUDENT);
		clubs.delete(club);
	}

	private ClubDetail detailOf(Club club, long userId) {
		return ClubDetail.of(club, members.countByClubId(club.getId()),
				members.existsByClubIdAndUserId(club.getId(), userId));
	}

	private static ApiException alreadyMember() {
		return new ApiException(ErrorCode.ALREADY_JOINED, "You are already a member of this club.");
	}

	private static ApiException nameTaken() {
		return new ApiException(ErrorCode.CLUB_NAME_TAKEN, "A club with this name already exists.",
				Map.of("name", "A club with this name already exists."));
	}

	public static ApiException notFound() {
		return Problems.notFound("This club could not be found. It may have been removed.");
	}

	/** The student who will manage the club; anyone else is refused with a message on the e-mail field. */
	private User clubManager(String email) {
		User user = users.findByEmail(email)
			.orElseThrow(() -> managerProblem("No CampusHub account uses this e-mail. The student must sign up first."));
		if (user.getStatus() == AccountStatus.PENDING_VERIFICATION) {
			throw managerProblem("This student has not verified their e-mail yet.");
		}
		if (user.getStatus() != AccountStatus.ACTIVE) {
			throw managerProblem("This account is disabled.");
		}
		if (user.getRole() == Role.CLUB_MANAGER) {
			throw managerProblem("This student already manages a club.");
		}
		if (user.getRole() != Role.STUDENT) {
			throw managerProblem("Only a student can be a Club Manager.");
		}
		return user;
	}

	private static ApiException managerProblem(String message) {
		return new ApiException(ErrorCode.VALIDATION_FAILED, "Please check the highlighted fields.",
				Map.of("managerEmail", message));
	}

}
