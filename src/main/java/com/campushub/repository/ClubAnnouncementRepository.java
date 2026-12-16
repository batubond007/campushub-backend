package com.campushub.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.campushub.model.ClubAnnouncement;

public interface ClubAnnouncementRepository extends JpaRepository<ClubAnnouncement, Long> {

	/** One club's announcements; the order (newest first) comes with the Pageable. */
	Page<ClubAnnouncement> findByClubId(Long clubId, Pageable pageable);

	/** An announcement of this club; another club's announcement is "not found" here. */
	Optional<ClubAnnouncement> findByIdAndClubId(Long id, Long clubId);

}
