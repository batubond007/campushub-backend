package com.campushub.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.campushub.model.Event;
import com.campushub.model.EventParticipant;

public interface EventParticipantRepository extends JpaRepository<EventParticipant, Long> {

	boolean existsByEventIdAndUserId(Long eventId, Long userId);

	long countByEventId(Long eventId);

	@Modifying
	@Query("delete from EventParticipant p where p.eventId = :eventId and p.userId = :userId")
	int deleteByEventIdAndUserId(@Param("eventId") Long eventId, @Param("userId") Long userId);

	/** Which of these events the user has joined (marks "Attending" on one page of the list). */
	@Query("select p.eventId from EventParticipant p where p.userId = :userId and p.eventId in :eventIds")
	Set<Long> joinedAmong(@Param("userId") Long userId, @Param("eventIds") Collection<Long> eventIds);

	/** "I'm Attending": the user's events that have not ended yet, soonest first. */
	@Query("""
			select e from Event e
			where e.endTime > :now
			  and e.id in (select p.eventId from EventParticipant p where p.userId = :userId)
			order by e.startTime asc, e.id asc
			""")
	List<Event> upcomingJoinedBy(@Param("userId") Long userId, @Param("now") Instant now);

}
