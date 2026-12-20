package com.campushub.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** COD-19: {@code POST /api/study-groups} body ({@code CreateStudyGroupRequest} in the frontend). All required (AC-01). */
public record CreateStudyGroupRequest(
		@NotBlank(message = "Group name is required.")
		@Size(max = 100, message = "Group name can be at most 100 characters.") String name,
		@NotBlank(message = "Course or topic is required.")
		@Size(max = 100, message = "Course or topic can be at most 100 characters.") String course,
		@NotBlank(message = "Description is required.")
		@Size(max = 1000, message = "Description can be at most 1000 characters.") String description) {
}
