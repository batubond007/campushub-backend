package com.campushub.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** COD-15 / US-07: a student who has joined an event (table {@code event_participants}, see V6). */
@Entity
@Table(name = "event_participants")
public class EventParticipant {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "event_id", nullable = false)
	private Long eventId;

	@Column(name = "user_id", nullable = false)
	private Long userId;

	@Column(name = "joined_at", nullable = false)
	private Instant joinedAt;

	protected EventParticipant() {
	}

	public EventParticipant(Long eventId, Long userId, Instant joinedAt) {
		this.eventId = eventId;
		this.userId = userId;
		this.joinedAt = joinedAt;
	}

	public Long getId() {
		return id;
	}

	public Long getEventId() {
		return eventId;
	}

	public Long getUserId() {
		return userId;
	}

	public Instant getJoinedAt() {
		return joinedAt;
	}

}
