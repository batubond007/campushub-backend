package com.campushub.model;

import java.time.Instant;
import java.util.Locale;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

/** A student club (table {@code clubs}, see V5__clubs.sql). */
@Entity
@Table(name = "clubs")
public class Club {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 100)
	private String name;

	/** {@link #key(String)} of the name: the database keeps it unique, so names are unique ignoring case. */
	@Column(name = "name_key", nullable = false, unique = true, length = 100)
	private String nameKey;

	@Column(nullable = false, length = 1000)
	private String description;

	/** The student who manages the club (role CLUB_MANAGER). */
	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "manager_id", nullable = false, unique = true)
	private User manager;

	@Column(name = "created_by", nullable = false)
	private Long createdBy;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected Club() {
	}

	public Club(String name, String description, User manager, Long createdBy, Instant createdAt) {
		this.name = name;
		this.nameKey = key(name);
		this.description = description;
		this.manager = manager;
		this.createdBy = createdBy;
		this.createdAt = createdAt;
	}

	/**
	 * The name compared ignoring case. In Java, not with SQL's LOWER/UPPER, so the result does not depend on the
	 * database or the server's locale (e.g. Turkish "i" / "İ").
	 */
	public static String key(String name) {
		return name.trim().toLowerCase(Locale.ROOT);
	}

	public Long getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public String getDescription() {
		return description;
	}

	public User getManager() {
		return manager;
	}

	/** COD-16: true when this user is the club's Club Manager (compares ids, so the manager is not loaded). */
	public boolean isManagedBy(long userId) {
		return manager.getId() != null && manager.getId() == userId;
	}

	/** COD-119 / COD-16: a University Admin or the club's own Club Manager edits the club's details. */
	public void update(String name, String description) {
		this.name = name;
		this.nameKey = key(name);
		this.description = description;
	}

	/** COD-119: a University Admin hands the club to another student. */
	public void setManager(User manager) {
		this.manager = manager;
	}

	public Long getCreatedBy() {
		return createdBy;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

}
