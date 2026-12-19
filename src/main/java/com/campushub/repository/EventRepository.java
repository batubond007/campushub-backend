package com.campushub.repository;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.campushub.model.Event;

public interface EventRepository extends JpaRepository<Event, Long> {

	/** Events that have not ended yet; the sort comes with the Pageable. */
	Page<Event> findByEndTimeAfter(Instant now, Pageable pageable);

	/** COD-15: events that ended between {@code from} (exclusive) and {@code to} (inclusive), newest first. */
	List<Event> findByEndTimeGreaterThanAndEndTimeLessThanEqualOrderByStartTimeDescIdDesc(Instant from, Instant to);

}
