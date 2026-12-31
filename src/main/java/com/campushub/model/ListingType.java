package com.campushub.model;

/**
 * COD-23 (US-15): what a listing is for. Same values as {@code ListingType} in the frontend's
 * {@code src/features/listings/types.ts}.
 */
public enum ListingType {

	/** A second-hand item the owner offers. */
	SECOND_HAND,

	/** Something the owner has lost. */
	LOST,

	/** Something the owner has found. */
	FOUND

}
