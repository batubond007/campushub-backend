package com.campushub.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import com.campushub.model.Event;

public interface EventRepository extends JpaRepository<Event, Long> {

	/**
	 * COD-17: the event, locked until the transaction ends, so two students joining at the same moment cannot both
	 * take the last place of a club event.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select e from Event e where e.id = :id")
	Optional<Event> findByIdForUpdate(@Param("id") Long id);

	/** Events that have not ended yet; the sort comes with the Pageable. */
	Page<Event> findByEndTimeAfter(Instant now, Pageable pageable);

	/** COD-15: events that ended between {@code from} (exclusive) and {@code to} (inclusive), newest first. */
	List<Event> findByEndTimeGreaterThanAndEndTimeLessThanEqualOrderByStartTimeDescIdDesc(Instant from, Instant to);

}
