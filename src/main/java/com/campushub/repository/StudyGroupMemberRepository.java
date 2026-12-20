package com.campushub.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.campushub.model.StudyGroupMember;

public interface StudyGroupMemberRepository extends JpaRepository<StudyGroupMember, Long> {

	boolean existsByGroupIdAndUserId(Long groupId, Long userId);

	long countByGroupId(Long groupId);

	/** The members' names, in the order they joined (the creator first). */
	@Query("""
			select u.fullName from StudyGroupMember m join User u on u.id = m.userId
			where m.groupId = :groupId
			order by m.joinedAt asc, m.id asc
			""")
	List<String> memberNames(@Param("groupId") Long groupId);

	/** How many members each of these groups has, in one query for one page of the list. */
	@Query("""
			select m.groupId as groupId, count(m) as members from StudyGroupMember m
			where m.groupId in :groupIds
			group by m.groupId
			""")
	List<MemberCount> countsFor(@Param("groupIds") Collection<Long> groupIds);

	interface MemberCount {

		Long getGroupId();

		long getMembers();

	}

}
