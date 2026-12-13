package com.campushub.repository;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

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

}
