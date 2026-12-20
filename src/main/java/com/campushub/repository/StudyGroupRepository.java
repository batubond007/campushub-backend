package com.campushub.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.campushub.model.StudyGroup;

public interface StudyGroupRepository extends JpaRepository<StudyGroup, Long> {

	/** Every study group; the creator is loaded in the same query, since the list shows their name. */
	@EntityGraph(attributePaths = "createdBy")
	Page<StudyGroup> findAllBy(Pageable pageable);

}
