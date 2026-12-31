package com.campushub.dto;

import java.time.Instant;

import com.campushub.model.Listing;
import com.campushub.model.ListingType;

/**
 * COD-23 (US-15): one listing's page, and the answer to create and close ({@code ListingDetail} in the frontend).
 * {@code closedAt} is null while the listing is open; {@code mine} is true when the signed-in user is its owner, the
 * only one who can close it.
 */
public record ListingDetail(Long id, ListingType type, String title, String description, String ownerName,
		Instant createdAt, Instant closedAt, boolean closed, boolean mine) {

	public static ListingDetail of(Listing listing, long userId) {
		return new ListingDetail(listing.getId(), listing.getType(), listing.getTitle(), listing.getDescription(),
				listing.getCreatedBy().getFullName(), listing.getCreatedAt(), listing.getClosedAt(),
				listing.isClosed(), listing.getCreatedBy().getId() == userId);
	}

}
