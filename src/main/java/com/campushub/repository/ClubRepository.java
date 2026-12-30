package com.campushub.repository;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.campushub.model.Club;

public interface ClubRepository extends JpaRepository<Club, Long> {

	/** @param nameKey {@link Club#key(String)} of the name */
	boolean existsByNameKey(String nameKey);

	/** Another club (not {@code id}) already has this name; for editing a club. */
	boolean existsByNameKeyAndIdNot(String nameKey, Long id);

	/** Every club; the manager is loaded in the same query, since the list shows the manager's name. */
	@EntityGraph(attributePaths = "manager")
	Page<Club> findAllBy(Pageable pageable);

	/** The clubs this user manages, A to Z (one today, but the profile is ready for more). */
	@EntityGraph(attributePaths = "manager")
	List<Club> findByManagerIdOrderByNameAsc(Long managerId);

	/** COD-158 / US-27: the clubs this user has joined, A to Z; the manager is loaded too, like in the list. */
	@EntityGraph(attributePaths = "manager")
	@Query("select c from Club c where exists "
			+ "(select m from ClubMember m where m.clubId = c.id and m.userId = :userId) order by c.name")
	List<Club> findJoinedBy(@Param("userId") Long userId);

}
