package com.campushub.dto;

import java.time.Instant;

import com.campushub.model.StudyGroup;

/** COD-19: a study group in the list ({@code StudyGroup} in the frontend's {@code src/features/studyGroups/types.ts}). */
public record StudyGroupSummary(Long id, String name, String course, String description, String creatorName,
		long memberCount, Instant createdAt) {

	public static StudyGroupSummary of(StudyGroup group, long memberCount) {
		return new StudyGroupSummary(group.getId(), group.getName(), group.getCourse(), group.getDescription(),
				group.getCreatedBy().getFullName(), memberCount, group.getCreatedAt());
	}

}
