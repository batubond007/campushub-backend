package com.campushub.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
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

import com.campushub.dto.Announcement;
import com.campushub.dto.AnnouncementRequest;
import com.campushub.dto.PageResponse;
import com.campushub.security.CurrentUser;
import com.campushub.service.ClubAnnouncementService;

/**
 * COD-16 / US-08: {@code /api/clubs/{clubId}/announcements}. Every signed-in user reads a club's announcements;
 * only the club's own Club Manager posts, edits and deletes them (403 FORBIDDEN for everyone else, also for the
 * manager of another club).
 */
@RestController
@RequestMapping("/api/clubs/{clubId}/announcements")
public class ClubAnnouncementController {

	private final ClubAnnouncementService announcements;

	public ClubAnnouncementController(ClubAnnouncementService announcements) {
		this.announcements = announcements;
	}

	/**
	 * AC-03: newest first, same paging as {@code GET /api/events} ({@code page} from 0, {@code size} 1–50,
	 * defaults 0 and 10). 404 NOT_FOUND when the club does not exist.
	 */
	@GetMapping
	public PageResponse<Announcement> list(@PathVariable String clubId,
			@RequestParam(defaultValue = "0") @Min(value = 0, message = "page must be a whole number, 0 or more.") int page,
			@RequestParam(defaultValue = "10") @Min(value = 1, message = "size must be a whole number from 1 to 50.")
			@Max(value = EventController.MAX_PAGE_SIZE, message = "size must be a whole number from 1 to 50.") int size) {
		return announcements.list(ClubController.clubId(clubId), page, size);
	}

	/** AC-02: the club's Club Manager posts. Errors: 403 FORBIDDEN, 404 NOT_FOUND, VALIDATION_FAILED with fieldErrors. */
	@PostMapping
	public Announcement create(@AuthenticationPrincipal Jwt jwt, @PathVariable String clubId,
			@Valid @RequestBody AnnouncementRequest request) {
		return announcements.create(CurrentUser.id(jwt), ClubController.clubId(clubId), request);
	}

	/** AC-04: the club's Club Manager edits. Errors: 403 FORBIDDEN, 404 NOT_FOUND, VALIDATION_FAILED with fieldErrors. */
	@PutMapping("/{id}")
	public Announcement update(@AuthenticationPrincipal Jwt jwt, @PathVariable String clubId, @PathVariable String id,
			@Valid @RequestBody AnnouncementRequest request) {
		return announcements.update(CurrentUser.id(jwt), ClubController.clubId(clubId), announcementId(id), request);
	}

	/** AC-04: the club's Club Manager deletes. 204 No Content; 403 FORBIDDEN, 404 NOT_FOUND. */
	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String clubId, @PathVariable String id) {
		announcements.delete(CurrentUser.id(jwt), ClubController.clubId(clubId), announcementId(id));
	}

	/** A non-numeric id cannot exist, so it is a 404, not a 400. */
	private static long announcementId(String id) {
		try {
			return Long.parseLong(id);
		}
		catch (NumberFormatException ex) {
			throw ClubAnnouncementService.notFound();
		}
	}

}
