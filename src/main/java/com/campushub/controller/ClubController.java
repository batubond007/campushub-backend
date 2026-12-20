package com.campushub.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import com.campushub.dto.ChangeManagerRequest;
import com.campushub.dto.ClubDetail;
import com.campushub.dto.ClubSummary;
import com.campushub.dto.CreateClubEventRequest;
import com.campushub.dto.CreateClubRequest;
import com.campushub.dto.EventDetail;
import com.campushub.dto.ManagerCandidate;
import com.campushub.dto.PageResponse;
import com.campushub.dto.UpdateClubRequest;
import com.campushub.security.CurrentUser;
import com.campushub.service.ClubService;
import com.campushub.service.EventService;

/**
 * {@code /api/clubs}: every signed-in user can list clubs and open one; only University Admins create and delete them
 * and change their Club Manager (COD-119 / US-23). A club's details are edited by a University Admin or by the
 * club's own Club Manager (COD-16 / US-08). Announcements: see {@link ClubAnnouncementController}.
 */
@RestController
@RequestMapping("/api/clubs")
public class ClubController {

	private final ClubService clubs;

	private final EventService events;

	public ClubController(ClubService clubs, EventService events) {
		this.clubs = clubs;
		this.events = events;
	}

	/** Same paging as {@code GET /api/events}: {@code page} from 0, {@code size} 1–50 (defaults 0 and 20). */
	@GetMapping
	public PageResponse<ClubSummary> list(
			@RequestParam(defaultValue = "0") @Min(value = 0, message = "page must be a whole number, 0 or more.") int page,
			@RequestParam(defaultValue = "20") @Min(value = 1, message = "size must be a whole number from 1 to 50.")
			@Max(value = EventController.MAX_PAGE_SIZE, message = "size must be a whole number from 1 to 50.") int size) {
		return clubs.list(page, size);
	}

	/**
	 * University Admins only (403 FORBIDDEN otherwise): verified students without a club whose name or e-mail
	 * contains {@code q} (empty = the first ones A to Z), at most 10. Used by the Create club form.
	 */
	@GetMapping("/manager-candidates")
	public List<ManagerCandidate> managerCandidates(@RequestParam(defaultValue = "") String q) {
		return clubs.managerCandidates(q);
	}

	/**
	 * University Admins only (403 FORBIDDEN otherwise). Errors: VALIDATION_FAILED with fieldErrors (also for a
	 * manager e-mail that is not an active student's), 409 CLUB_NAME_TAKEN.
	 */
	@PostMapping
	public ClubSummary create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateClubRequest request) {
		return clubs.create(CurrentUser.id(jwt), request);
	}

	/**
	 * One club; every signed-in user. COD-18: with {@code memberCount} and {@code member} (has the signed-in user
	 * joined it). 404 NOT_FOUND when it does not exist (also for a non-numeric id).
	 */
	@GetMapping("/{id}")
	public ClubDetail get(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
		return clubs.get(clubId(id), CurrentUser.id(jwt));
	}

	/**
	 * COD-18 / US-10: join a club (Students and Club Managers; 403 FORBIDDEN otherwise). Answers the club with
	 * {@code member = true}. Errors: 404 NOT_FOUND, 409 ALREADY_JOINED.
	 */
	@PostMapping("/{id}/membership")
	public ClubDetail join(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
		return clubs.join(CurrentUser.id(jwt), clubId(id));
	}

	/**
	 * COD-18 / AC-03: leave a club. Answers the club with {@code member = false}; leaving when not a member is not
	 * an error. Errors: 404 NOT_FOUND.
	 */
	@DeleteMapping("/{id}/membership")
	public ClubDetail leave(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
		return clubs.leave(CurrentUser.id(jwt), clubId(id));
	}

	/**
	 * COD-119 / COD-16: a University Admin or the club's own Club Manager (403 FORBIDDEN for everyone else, also
	 * for the manager of another club): new name and description. Errors: 404 NOT_FOUND, VALIDATION_FAILED with
	 * fieldErrors, 409 CLUB_NAME_TAKEN.
	 */
	@PutMapping("/{id}")
	public ClubSummary update(@AuthenticationPrincipal Jwt jwt, @PathVariable String id,
			@Valid @RequestBody UpdateClubRequest request) {
		return clubs.update(CurrentUser.id(jwt), clubId(id), request);
	}

	/**
	 * COD-17 / US-09: the club's own Club Manager creates a club event with a participation quota (403 FORBIDDEN
	 * for everyone else, also for the manager of another club). Answers the new event with {@code capacity} and
	 * {@code placesLeft}; it then opens at {@code /api/events/{id}} like every event. Errors: 404 NOT_FOUND,
	 * VALIDATION_FAILED with fieldErrors (also {@code capacity}).
	 */
	@PostMapping("/{id}/events")
	public EventDetail createEvent(@AuthenticationPrincipal Jwt jwt, @PathVariable String id,
			@Valid @RequestBody CreateClubEventRequest request) {
		return events.createForClub(CurrentUser.id(jwt), clubId(id), request);
	}

	/** COD-119: University Admins only (403 FORBIDDEN otherwise). 204 No Content; 404 NOT_FOUND. */
	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@PathVariable String id) {
		clubs.delete(clubId(id));
	}

	/**
	 * COD-119: University Admins only (403 FORBIDDEN otherwise). The student in {@code managerEmail} becomes the
	 * Club Manager; the previous one goes back to Student. Errors: 404 NOT_FOUND, VALIDATION_FAILED with
	 * fieldErrors.managerEmail.
	 */
	@PutMapping("/{id}/manager")
	public ClubSummary changeManager(@PathVariable String id, @Valid @RequestBody ChangeManagerRequest request) {
		return clubs.changeManager(clubId(id), request);
	}

	/** A non-numeric id ({@code /api/clubs/abc}) cannot exist, so it is a 404, not a 400. */
	static long clubId(String id) {
		try {
			return Long.parseLong(id);
		}
		catch (NumberFormatException ex) {
			throw ClubService.notFound();
		}
	}

}
