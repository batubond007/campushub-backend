package com.campushub.service;

import java.time.Clock;
import java.time.Instant;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campushub.dto.Announcement;
import com.campushub.dto.AnnouncementRequest;
import com.campushub.dto.PageResponse;
import com.campushub.exception.ApiException;
import com.campushub.exception.Problems;
import com.campushub.model.Club;
import com.campushub.model.ClubAnnouncement;
import com.campushub.repository.ClubAnnouncementRepository;
import com.campushub.repository.ClubRepository;
import com.campushub.security.DeveloperAdmins;

/**
 * COD-16 / US-08: announcements on a club's page. Every signed-in user reads them; only the club's own Club Manager
 * posts, edits and deletes them (the CLUB_MANAGER role is also checked per URL in SecurityConfig).
 */
@Service
public class ClubAnnouncementService {

	/** AC-03: newest first; the id keeps announcements posted in the same instant in a fixed order. */
	private static final Sort NEWEST_FIRST = Sort.by("createdAt").descending().and(Sort.by("id").descending());

	private final ClubAnnouncementRepository announcements;

	private final ClubRepository clubs;

	private final Clock clock;

	private final DeveloperAdmins developerAdmins;

	public ClubAnnouncementService(ClubAnnouncementRepository announcements, ClubRepository clubs, Clock clock,
			DeveloperAdmins developerAdmins) {
		this.announcements = announcements;
		this.clubs = clubs;
		this.clock = clock;
		this.developerAdmins = developerAdmins;
	}

	/**
	 * AC-03: one club's announcements, newest first. A page past the end has no content (not an error).
	 *
	 * @throws ApiException NOT_FOUND when there is no such club
	 */
	@Transactional(readOnly = true)
	public PageResponse<Announcement> list(long clubId, int page, int size) {
		if (!clubs.existsById(clubId)) {
			throw ClubService.notFound();
		}
		var result = announcements.findByClubId(clubId, PageRequest.of(page, size, NEWEST_FIRST));
		return PageResponse.of(result, Announcement::of);
	}

	/**
	 * AC-02: the club's manager posts an announcement.
	 *
	 * @throws ApiException NOT_FOUND when there is no such club, FORBIDDEN when the user does not manage it
	 */
	@Transactional
	@PreAuthorize("hasRole('CLUB_MANAGER')")
	public Announcement create(long userId, long clubId, AnnouncementRequest request) {
		Club club = managedClub(userId, clubId);
		ClubAnnouncement announcement = announcements.save(new ClubAnnouncement(club.getId(), request.title().trim(),
				request.body().trim(), clock.instant()));
		return Announcement.of(announcement);
	}

	/**
	 * AC-04: the club's manager edits an announcement; it keeps its place on the page.
	 *
	 * @throws ApiException NOT_FOUND when there is no such club or announcement, FORBIDDEN when the user does not
	 * manage the club
	 */
	@Transactional
	@PreAuthorize("hasRole('CLUB_MANAGER')")
	public Announcement update(long userId, long clubId, long announcementId, AnnouncementRequest request) {
		managedClub(userId, clubId);
		ClubAnnouncement announcement = find(clubId, announcementId);
		Instant now = clock.instant();
		announcement.update(request.title().trim(), request.body().trim(), now);
		return Announcement.of(announcements.save(announcement));
	}

	/**
	 * AC-04: the club's manager deletes an announcement.
	 *
	 * @throws ApiException NOT_FOUND when there is no such club or announcement, FORBIDDEN when the user does not
	 * manage the club
	 */
	@Transactional
	@PreAuthorize("hasRole('CLUB_MANAGER')")
	public void delete(long userId, long clubId, long announcementId) {
		managedClub(userId, clubId);
		announcements.delete(find(clubId, announcementId));
	}

	public static ApiException notFound() {
		return Problems.notFound("This announcement could not be found. It may have been removed.");
	}

	/**
	 * The club, if this user is its Club Manager; another club's manager gets 403 like everyone else.
	 * COD-133: a Developer Admin may act for every club.
	 */
	private Club managedClub(long userId, long clubId) {
		Club club = clubs.findById(clubId).orElseThrow(ClubService::notFound);
		if (!club.isManagedBy(userId) && !developerAdmins.isDeveloperAdmin(userId)) {
			throw Problems.forbidden();
		}
		return club;
	}

	private ClubAnnouncement find(long clubId, long announcementId) {
		return announcements.findByIdAndClubId(announcementId, clubId).orElseThrow(ClubAnnouncementService::notFound);
	}

}
