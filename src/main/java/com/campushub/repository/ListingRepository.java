package com.campushub.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.campushub.model.Listing;

public interface ListingRepository extends JpaRepository<Listing, Long> {

	/**
	 * COD-24 (US-16): the open listings whose title or description contains {@code text} (lower case; empty = all),
	 * in the order of the {@link Pageable}. Closed listings are not shown. The owner is loaded in the same query,
	 * since the list shows their name.
	 */
	@EntityGraph(attributePaths = "createdBy")
	@Query(value = """
			select l from Listing l
			where l.closedAt is null
			  and (lower(l.title) like concat('%', :text, '%') or lower(l.description) like concat('%', :text, '%'))""",
			countQuery = """
			select count(l) from Listing l
			where l.closedAt is null
			  and (lower(l.title) like concat('%', :text, '%') or lower(l.description) like concat('%', :text, '%'))""")
	Page<Listing> searchOpen(@Param("text") String text, Pageable pageable);

}
