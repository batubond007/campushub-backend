package com.campushub.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** COD-19: a member of a study group (table {@code study_group_members}, see V8). */
@Entity
@Table(name = "study_group_members")
public class StudyGroupMember {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "group_id", nullable = false)
	private Long groupId;

	@Column(name = "user_id", nullable = false)
	private Long userId;

	@Column(name = "joined_at", nullable = false)
	private Instant joinedAt;

	protected StudyGroupMember() {
	}

	public StudyGroupMember(Long groupId, Long userId, Instant joinedAt) {
		this.groupId = groupId;
		this.userId = userId;
		this.joinedAt = joinedAt;
	}

	public Long getId() {
		return id;
	}

	public Long getGroupId() {
		return groupId;
	}

	public Long getUserId() {
		return userId;
	}

	public Instant getJoinedAt() {
		return joinedAt;
	}

}
