package com.campushub.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import com.campushub.dto.CreateListingRequest;
import com.campushub.dto.ListingDetail;
import com.campushub.dto.ListingSummary;
import com.campushub.dto.PageResponse;
import com.campushub.security.CurrentUser;
import com.campushub.service.ListingService;

/**
 * COD-23 (US-15) and COD-24 (US-16) {@code /api/listings}: every signed-in user can browse and search the open
 * listings and open one; students (and Club Managers, who are students too) create them, and only the owner closes
 * one.
 */
@RestController
@RequestMapping("/api/listings")
public class ListingController {

	/** The longest search text, like a listing title. */
	static final int MAX_QUERY_LENGTH = 100;

	private final ListingService listings;

	public ListingController(ListingService listings) {
		this.listings = listings;
	}

	/**
	 * Open listings, newest first; {@code q} (optional) keeps those whose title or description contains it. Same
	 * paging as {@code GET /api/events}: {@code page} from 0, {@code size} 1–50 (defaults 0 and 20).
	 */
	@GetMapping
	public PageResponse<ListingSummary> list(
			@RequestParam(defaultValue = "") @Size(max = MAX_QUERY_LENGTH,
					message = "The search text can be at most 100 characters.") String q,
			@RequestParam(defaultValue = "0") @Min(value = 0, message = "page must be a whole number, 0 or more.") int page,
			@RequestParam(defaultValue = "20") @Min(value = 1, message = "size must be a whole number from 1 to 50.")
			@Max(value = EventController.MAX_PAGE_SIZE, message = "size must be a whole number from 1 to 50.") int size) {
		return listings.list(q, page, size);
	}

	/**
	 * Students and Club Managers (403 FORBIDDEN otherwise). Errors: VALIDATION_FAILED with fieldErrors {@code type},
	 * {@code title}, {@code description}.
	 */
	@PostMapping
	public ListingDetail create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateListingRequest request) {
		return listings.create(CurrentUser.id(jwt), request);
	}

	/** One listing; every signed-in user. 404 NOT_FOUND when it does not exist (also for a non-numeric id). */
	@GetMapping("/{id}")
	public ListingDetail get(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
		return listings.get(listingId(id), CurrentUser.id(jwt));
	}

	/** Only the listing's owner (403 FORBIDDEN otherwise). Answers the closed listing; closing again changes nothing. */
	@PostMapping("/{id}/close")
	public ListingDetail close(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
		return listings.close(listingId(id), CurrentUser.id(jwt));
	}

	/** A non-numeric id ({@code /api/listings/abc}) cannot exist, so it is a 404, not a 400. */
	private static long listingId(String id) {
		try {
			return Long.parseLong(id);
		}
		catch (NumberFormatException ex) {
			throw ListingService.notFound();
		}
	}

}
