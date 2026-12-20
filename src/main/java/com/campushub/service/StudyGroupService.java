package com.campushub.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campushub.dto.CreateStudyGroupRequest;
import com.campushub.dto.PageResponse;
import com.campushub.dto.StudyGroupDetail;
import com.campushub.dto.StudyGroupSummary;
import com.campushub.exception.ApiException;
import com.campushub.exception.Problems;
import com.campushub.model.StudyGroup;
import com.campushub.model.StudyGroupMember;
import com.campushub.model.User;
import com.campushub.repository.StudyGroupMemberRepository;
import com.campushub.repository.StudyGroupRepository;
import com.campushub.repository.UserRepository;

/** COD-19: study groups that students create to find study partners. */
@Service
public class StudyGroupService {

	private static final Sort NEWEST_FIRST = Sort.by("createdAt").descending().and(Sort.by("id").descending());

	private final StudyGroupRepository groups;

	private final StudyGroupMemberRepository members;

	private final UserRepository users;

	private final Clock clock;

	public StudyGroupService(StudyGroupRepository groups, StudyGroupMemberRepository members, UserRepository users,
			Clock clock) {
		this.groups = groups;
		this.members = members;
		this.users = users;
		this.clock = clock;
	}

	/** Every study group, newest first. A page past the end has no content (not an error). */
	@Transactional(readOnly = true)
	public PageResponse<StudyGroupSummary> list(int page, int size) {
		Page<StudyGroup> result = groups.findAllBy(PageRequest.of(page, size, NEWEST_FIRST));
		List<Long> ids = result.getContent().stream().map(StudyGroup::getId).toList();
		Map<Long, Long> counts = ids.isEmpty() ? Map.of()
				: members.countsFor(ids)
					.stream()
					.collect(Collectors.toMap(StudyGroupMemberRepository.MemberCount::getGroupId,
							StudyGroupMemberRepository.MemberCount::getMembers));
		return PageResponse.of(result, (group) -> StudyGroupSummary.of(group, counts.getOrDefault(group.getId(), 0L)));
	}

	/**
	 * COD-19: a student creates a study group (AC-01: name, course/topic and description are required, checked by
	 * Bean Validation on the request) and becomes its first member in the same transaction (AC-02). Club Managers
	 * are students too; admins get 403.
	 */
	@Transactional
	@PreAuthorize("hasAnyRole('STUDENT', 'CLUB_MANAGER')")
	public StudyGroupDetail create(long userId, CreateStudyGroupRequest request) {
		User creator = users.findById(userId).orElseThrow(Problems::unauthenticated);
		Instant now = clock.instant();
		StudyGroup group = groups.save(new StudyGroup(request.name().trim(), request.course().trim(),
				request.description().trim(), creator, now));
		members.save(new StudyGroupMember(group.getId(), userId, now));
		return StudyGroupDetail.of(group, List.of(creator.getFullName()), true);
	}

	/**
	 * One study group's page; every signed-in user.
	 *
	 * @throws ApiException NOT_FOUND when there is no such group
	 */
	@Transactional(readOnly = true)
	public StudyGroupDetail get(long id, long userId) {
		StudyGroup group = groups.findById(id).orElseThrow(StudyGroupService::notFound);
		return StudyGroupDetail.of(group, members.memberNames(id), members.existsByGroupIdAndUserId(id, userId));
	}

	public static ApiException notFound() {
		return Problems.notFound("This study group could not be found. It may have been removed.");
	}

}
