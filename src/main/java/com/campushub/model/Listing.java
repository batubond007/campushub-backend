package com.campushub.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** COD-23 (US-15): a listing (table {@code listings}, see V12__listings.sql). */
@Entity
@Table(name = "listings")
public class Listing {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ListingType type;

	@Column(nullable = false, length = 100)
	private String title;

	@Column(nullable = false, length = 1000)
	private String description;

	/** The student who created the listing: its owner, the only one who can close it (AC-02). */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "created_by", nullable = false)
	private User createdBy;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	/** When the owner closed the listing; null while it is open. */
	@Column(name = "closed_at")
	private Instant closedAt;

	protected Listing() {
	}

	public Listing(ListingType type, String title, String description, User createdBy, Instant createdAt) {
		this.type = type;
		this.title = title;
		this.description = description;
		this.createdBy = createdBy;
		this.createdAt = createdAt;
	}

	/** Closes the listing. A closed listing stays closed with its first closing time. */
	public void close(Instant at) {
		if (this.closedAt == null) {
			this.closedAt = at;
		}
	}

	public boolean isClosed() {
		return closedAt != null;
	}

	public Long getId() {
		return id;
	}

	public ListingType getType() {
		return type;
	}

	public String getTitle() {
		return title;
	}

	public String getDescription() {
		return description;
	}

	public User getCreatedBy() {
		return createdBy;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getClosedAt() {
		return closedAt;
	}

}
