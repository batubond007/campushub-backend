package com.campushub.dto;

import java.time.Instant;
import java.util.List;

import com.campushub.model.StudyGroup;

/**
 * COD-19: one study group's page and the answer to create ({@code StudyGroupDetail} in the frontend).
 * {@code members} are names in the order they joined (the creator first); {@code member} is true when the signed-in
 * user is one of them.
 */
public record StudyGroupDetail(Long id, String name, String course, String description, String creatorName,
		long memberCount, Instant createdAt, List<String> members, boolean member) {

	public static StudyGroupDetail of(StudyGroup group, List<String> members, boolean member) {
		return new StudyGroupDetail(group.getId(), group.getName(), group.getCourse(), group.getDescription(),
				group.getCreatedBy().getFullName(), members.size(), group.getCreatedAt(), members, member);
	}

}
