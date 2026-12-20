package com.campushub.model;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** COD-19: a study group (table {@code study_groups}, see V8__study_groups.sql). */
@Entity
@Table(name = "study_groups")
public class StudyGroup {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 100)
	private String name;

	/** The course or topic, free text (e.g. "MATH 119" or "Linear algebra"). */
	@Column(nullable = false, length = 100)
	private String course;

	@Column(nullable = false, length = 1000)
	private String description;

	/** The student who created the group; the group page shows their name. */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "created_by", nullable = false)
	private User createdBy;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected StudyGroup() {
	}

	public StudyGroup(String name, String course, String description, User createdBy, Instant createdAt) {
		this.name = name;
		this.course = course;
		this.description = description;
		this.createdBy = createdBy;
		this.createdAt = createdAt;
	}

	public Long getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public String getCourse() {
		return course;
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

}
