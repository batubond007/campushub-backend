package com.campushub.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** COD-18 / US-10: a student who has joined a club (table {@code club_members}, see V9). */
@Entity
@Table(name = "club_members")
public class ClubMember {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "club_id", nullable = false)
	private Long clubId;

	@Column(name = "user_id", nullable = false)
	private Long userId;

	@Column(name = "joined_at", nullable = false)
	private Instant joinedAt;

	protected ClubMember() {
	}

	public ClubMember(Long clubId, Long userId, Instant joinedAt) {
		this.clubId = clubId;
		this.userId = userId;
		this.joinedAt = joinedAt;
	}

	public Long getId() {
		return id;
	}

	public Long getClubId() {
		return clubId;
	}

	public Long getUserId() {
		return userId;
	}

	public Instant getJoinedAt() {
		return joinedAt;
	}

}
