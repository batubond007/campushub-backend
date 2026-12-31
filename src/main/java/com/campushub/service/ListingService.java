package com.campushub.service;

import java.time.Clock;
import java.util.Locale;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campushub.dto.CreateListingRequest;
import com.campushub.dto.ListingDetail;
import com.campushub.dto.ListingSummary;
import com.campushub.dto.PageResponse;
import com.campushub.exception.ApiException;
import com.campushub.exception.Problems;
import com.campushub.model.Listing;
import com.campushub.model.ListingType;
import com.campushub.model.User;
import com.campushub.repository.ListingRepository;
import com.campushub.repository.UserRepository;

/** COD-23 (US-15) and COD-24 (US-16): second-hand, lost and found listings that students create and close. */
@Service
public class ListingService {

	private static final Sort NEWEST_FIRST = Sort.by("createdAt").descending().and(Sort.by("id").descending());

	private final ListingRepository listings;

	private final UserRepository users;

	private final Clock clock;

	public ListingService(ListingRepository listings, UserRepository users, Clock clock) {
		this.listings = listings;
		this.users = users;
		this.clock = clock;
	}

	/**
	 * COD-24 (US-16): the open listings, newest first (AC-01); with {@code text}, only those whose title or
	 * description contains it, ignoring case (AC-02). Closed listings are not shown (AC-03). Every signed-in user. A
	 * page past the end has no content (not an error).
	 */
	@Transactional(readOnly = true)
	public PageResponse<ListingSummary> list(String text, int page, int size) {
		String needle = (text == null) ? "" : text.trim().toLowerCase(Locale.ROOT);
		return PageResponse.of(listings.searchOpen(needle, PageRequest.of(page, size, NEWEST_FIRST)),
				ListingSummary::of);
	}

	/**
	 * COD-23 (US-15): a student creates a listing. Type, title and description are required (AC-01), checked by
	 * Bean Validation on the request. Club Managers are students too; admins get 403.
	 */
	@Transactional
	@PreAuthorize("hasAnyRole('STUDENT', 'CLUB_MANAGER')")
	public ListingDetail create(long userId, CreateListingRequest request) {
		User owner = users.findById(userId).orElseThrow(Problems::unauthenticated);
		Listing listing = listings.save(new Listing(ListingType.valueOf(request.type()), request.title().trim(),
				request.description().trim(), owner, clock.instant()));
		return ListingDetail.of(listing, userId);
	}

	/**
	 * One listing's page; every signed-in user. A closed listing can still be opened, and shows that it is closed.
	 *
	 * @throws ApiException NOT_FOUND when there is no such listing
	 */
	@Transactional(readOnly = true)
	public ListingDetail get(long id, long userId) {
		return ListingDetail.of(listings.findById(id).orElseThrow(ListingService::notFound), userId);
	}

	/**
	 * COD-23 (US-15): only the owner can close the listing (AC-02); everyone else gets 403. After that it is no longer
	 * in the list. Closing a closed listing changes nothing.
	 *
	 * @throws ApiException NOT_FOUND when there is no such listing, FORBIDDEN when it is someone else's
	 */
	@Transactional
	public ListingDetail close(long id, long userId) {
		Listing listing = listings.findById(id).orElseThrow(ListingService::notFound);
		if (listing.getCreatedBy().getId() != userId) {
			throw Problems.forbidden();
		}
		listing.close(clock.instant());
		return ListingDetail.of(listing, userId);
	}

	public static ApiException notFound() {
		return Problems.notFound("This listing could not be found. It may have been removed.");
	}

}
