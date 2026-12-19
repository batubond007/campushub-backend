package com.campushub.dto;

import java.util.List;

/** Test tools: which accounts were deleted, and which were kept and why. */
public record DeleteAccountsResult(List<String> deleted, List<Skipped> skipped) {

	public record Skipped(String email, String reason) {
	}

}
