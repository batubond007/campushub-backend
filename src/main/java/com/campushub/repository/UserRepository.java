package com.campushub.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.campushub.model.AccountStatus;
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.util.Emails;

public interface UserRepository extends JpaRepository<User, Long> {

	/** @param email already normalized (trimmed, lower-case), see {@link Emails#normalize(String)} */
	Optional<User> findByEmail(String email);

	/**
	 * Accounts with this role and status whose name or e-mail contains {@code text} (lower case; empty = all),
	 * A to Z by name. COD-119: the students a University Admin can pick as a Club Manager.
	 */
	@Query("""
			select u from User u
			where u.role = :role and u.status = :status
			  and (lower(u.fullName) like concat('%', :text, '%') or u.email like concat('%', :text, '%'))
			order by u.fullName, u.id""")
	List<User> search(@Param("role") Role role, @Param("status") AccountStatus status, @Param("text") String text,
			Pageable pageable);

	/**
	 * Every account whose name or e-mail contains {@code text} (lower case; empty = all), in the order of the
	 * {@link Pageable}. COD-13 (US-05): user and role management.
	 */
	@Query(value = """
			select u from User u
			where lower(u.fullName) like concat('%', :text, '%') or u.email like concat('%', :text, '%')""",
			countQuery = """
			select count(u) from User u
			where lower(u.fullName) like concat('%', :text, '%') or u.email like concat('%', :text, '%')""")
	Page<User> searchAll(@Param("text") String text, Pageable pageable);

}
