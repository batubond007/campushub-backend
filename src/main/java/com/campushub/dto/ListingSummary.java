package com.campushub.dto;

import java.time.Instant;

import com.campushub.model.Listing;
import com.campushub.model.ListingType;

/** COD-24 (US-16): a listing in the list ({@code Listing} in the frontend's {@code src/features/listings/types.ts}). */
public record ListingSummary(Long id, ListingType type, String title, String description, String ownerName,
		Instant createdAt) {

	public static ListingSummary of(Listing listing) {
		return new ListingSummary(listing.getId(), listing.getType(), listing.getTitle(), listing.getDescription(),
				listing.getCreatedBy().getFullName(), listing.getCreatedAt());
	}

}
