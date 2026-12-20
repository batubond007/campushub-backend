package com.campushub.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** COD-16: an announcement on a club's page (table {@code club_announcements}, see V7__club_announcements.sql). */
@Entity
@Table(name = "club_announcements")
public class ClubAnnouncement {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "club_id", nullable = false)
	private Long clubId;

	@Column(nullable = false, length = 120)
	private String title;

	@Column(nullable = false, length = 2000)
	private String body;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	/** When the manager last edited it; {@code null} until then. */
	@Column(name = "updated_at")
	private Instant updatedAt;

	protected ClubAnnouncement() {
	}

	public ClubAnnouncement(Long clubId, String title, String body, Instant createdAt) {
		this.clubId = clubId;
		this.title = title;
		this.body = body;
		this.createdAt = createdAt;
	}

	/** COD-16 AC-04: the manager edits the text; the post date stays, so the order on the page does not change. */
	public void update(String title, String body, Instant now) {
		this.title = title;
		this.body = body;
		this.updatedAt = now;
	}

	public Long getId() {
		return id;
	}

	public Long getClubId() {
		return clubId;
	}

	public String getTitle() {
		return title;
	}

	public String getBody() {
		return body;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

}
