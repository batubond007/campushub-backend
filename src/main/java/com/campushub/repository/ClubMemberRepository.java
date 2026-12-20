package com.campushub.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.campushub.model.ClubMember;

public interface ClubMemberRepository extends JpaRepository<ClubMember, Long> {

	boolean existsByClubIdAndUserId(Long clubId, Long userId);

	long countByClubId(Long clubId);

	@Modifying
	@Query("delete from ClubMember m where m.clubId = :clubId and m.userId = :userId")
	int deleteByClubIdAndUserId(@Param("clubId") Long clubId, @Param("userId") Long userId);

}
