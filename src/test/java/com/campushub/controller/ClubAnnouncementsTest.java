package com.campushub.controller;

import static com.campushub.support.TestTokens.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.campushub.model.AccountStatus;
import com.campushub.model.Club;
import com.campushub.model.ClubAnnouncement;
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.repository.ClubAnnouncementRepository;
import com.campushub.repository.ClubRepository;
import com.campushub.repository.UserRepository;
import com.campushub.service.AccessTokenService;

/** COD-16 / US-08: a Club Manager edits their club and posts, edits and deletes its announcements. */
@SpringBootTest
@AutoConfigureMockMvc
class ClubAnnouncementsTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private ClubRepository clubs;

	@Autowired
	private ClubAnnouncementRepository announcements;

	@Autowired
	private UserRepository users;

	@Autowired
	private AccessTokenService tokens;

	private Club club;

	private String managerToken;

	private String otherManagerToken;

	private String studentToken;

	private String adminToken;

	@BeforeEach
	void setUp() {
		announcements.deleteAll();
		clubs.deleteAll();
		User admin = user(Role.UNIVERSITY_ADMIN);
		User manager = user(Role.CLUB_MANAGER);
		User otherManager = user(Role.CLUB_MANAGER);
		club = clubs.save(new Club("Robotics Club", "Robots and code", manager, admin.getId(), Instant.now()));
		clubs.save(new Club("Chess Club", "Chess", otherManager, admin.getId(), Instant.now()));
		managerToken = token(manager);
		otherManagerToken = token(otherManager);
		studentToken = token(user(Role.STUDENT));
		adminToken = token(admin);
	}

	/** A new account each time, so roles changed by one test never leak into another. */
	private User user(Role role) {
		String email = "u-" + UUID.randomUUID() + "@metu.edu.tr";
		return users.save(new User(email, "x", "Mert Aydın", role, AccountStatus.ACTIVE, Instant.now()));
	}

	private String token(User user) {
		return bearer(tokens.issue(user).value());
	}

	private static String body(String title, String text) {
		return "{\"title\": \" %s \", \"body\": \" %s \"}".formatted(title, text);
	}

	/** A JSON request with an optional access token. */
	private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String token,
			String body) {
		if (token != null) {
			request.header("Authorization", token);
		}
		return request.contentType(MediaType.APPLICATION_JSON).content(body);
	}

	private ResultActions editClub(String body, String token) throws Exception {
		return mvc.perform(json(put("/api/clubs/" + club.getId()), token, body));
	}

	private ResultActions postAnnouncement(Object clubId, String body, String token) throws Exception {
		return mvc.perform(json(post("/api/clubs/" + clubId + "/announcements"), token, body));
	}

	private ResultActions edit(Object clubId, Object id, String body, String token) throws Exception {
		return mvc.perform(json(put("/api/clubs/" + clubId + "/announcements/" + id), token, body));
	}

	private ResultActions remove(Object clubId, Object id, String token) throws Exception {
		return mvc.perform(delete("/api/clubs/" + clubId + "/announcements/" + id).header("Authorization", token));
	}

	private ResultActions list(Object clubId, String query, String token) throws Exception {
		return mvc.perform(get("/api/clubs/" + clubId + "/announcements" + query).header("Authorization", token));
	}

	private ClubAnnouncement saved(String title, int minutesAgo) {
		return announcements.save(new ClubAnnouncement(club.getId(), title, "Text of " + title,
				Instant.now().minus(minutesAgo, ChronoUnit.MINUTES)));
	}

	// AC-01

	@Test
	void theClubsManagerEditsTheClubProfile() throws Exception {
		editClub("{\"name\": \" Robotics Society \", \"description\": \" New text \"}", managerToken)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Robotics Society"))
			.andExpect(jsonPath("$.description").value("New text"))
			.andExpect(jsonPath("$.managerName").value("Mert Aydın"));

		assertThat(clubs.findById(club.getId()).orElseThrow().getDescription()).isEqualTo("New text");
	}

	@Test
	void onlyTheClubsManagerOrAUniversityAdminEditsTheClubProfile() throws Exception {
		String edit = "{\"name\": \"Hacked\", \"description\": \"Hacked\"}";
		for (String token : new String[] { otherManagerToken, studentToken }) {
			editClub(edit, token).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		}
		assertThat(clubs.findById(club.getId()).orElseThrow().getName()).isEqualTo("Robotics Club");

		// COD-119: University Admins still edit every club.
		editClub(edit, adminToken).andExpect(status().isOk());
	}

	// AC-02 and AC-03

	@Test
	void theManagerPostsAnAnnouncementThatEveryoneSees() throws Exception {
		postAnnouncement(club.getId(), body("Meeting on Friday", "Room B-204 at 18:00."), managerToken)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").isNumber())
			.andExpect(jsonPath("$.clubId").value(club.getId()))
			.andExpect(jsonPath("$.title").value("Meeting on Friday"))
			.andExpect(jsonPath("$.body").value("Room B-204 at 18:00."))
			.andExpect(jsonPath("$.createdAt").isNotEmpty())
			.andExpect(jsonPath("$.updatedAt").value(nullValue()));

		list(club.getId(), "", studentToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.content", hasSize(1)))
			.andExpect(jsonPath("$.content[0].title").value("Meeting on Friday"))
			.andExpect(jsonPath("$.totalElements").value(1));
	}

	@Test
	void announcementsAreListedNewestFirstOnePageAtATime() throws Exception {
		saved("Oldest", 30);
		saved("Newest", 1);
		saved("Middle", 10);

		list(club.getId(), "", studentToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.content[0].title").value("Newest"))
			.andExpect(jsonPath("$.content[1].title").value("Middle"))
			.andExpect(jsonPath("$.content[2].title").value("Oldest"));
		list(club.getId(), "?page=1&size=2", studentToken)
			.andExpect(jsonPath("$.content", hasSize(1)))
			.andExpect(jsonPath("$.content[0].title").value("Oldest"))
			.andExpect(jsonPath("$.totalPages").value(2));
		list(club.getId(), "?size=0", studentToken).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors.size").exists());
	}

	@Test
	void eachClubShowsOnlyItsOwnAnnouncements() throws Exception {
		saved("Robotics news", 1);
		long chessId = clubs.findAll().stream().filter((c) -> c.getName().equals("Chess Club")).findFirst()
			.orElseThrow().getId();
		list(chessId, "", studentToken).andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(0)));
	}

	@Test
	void titleAndTextAreRequired() throws Exception {
		postAnnouncement(club.getId(), "{\"title\": \" \", \"body\": \"\"}", managerToken).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.fieldErrors.title").value("Title is required."))
			.andExpect(jsonPath("$.fieldErrors.body").value("Text is required."));
		postAnnouncement(club.getId(), body("t".repeat(121), "x"), managerToken)
			.andExpect(jsonPath("$.fieldErrors.title").value("Title can be at most 120 characters."));
		assertThat(announcements.count()).isZero();
	}

	@Test
	void onlyTheClubsManagerPostsAnnouncements() throws Exception {
		postAnnouncement(club.getId(), body("Hi", "x"), otherManagerToken).andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		postAnnouncement(club.getId(), body("Hi", "x"), studentToken).andExpect(status().isForbidden());
		postAnnouncement(club.getId(), body("Hi", "x"), adminToken).andExpect(status().isForbidden());
		// The role is checked first: even an invalid body gets 403, not 400.
		postAnnouncement(club.getId(), "{}", studentToken).andExpect(status().isForbidden());
		assertThat(announcements.count()).isZero();
	}

	// AC-04

	@Test
	void theManagerEditsAnAnnouncementAndItKeepsItsPlace() throws Exception {
		ClubAnnouncement first = saved("Fist meeting", 10);
		saved("Newer", 1);

		edit(club.getId(), first.getId(), body("First meeting", "Moved to Room B-206."), managerToken)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(first.getId()))
			.andExpect(jsonPath("$.title").value("First meeting"))
			.andExpect(jsonPath("$.body").value("Moved to Room B-206."))
			.andExpect(jsonPath("$.updatedAt").isNotEmpty());

		list(club.getId(), "", studentToken)
			.andExpect(jsonPath("$.content[0].title").value("Newer"))
			.andExpect(jsonPath("$.content[1].title").value("First meeting"));
	}

	@Test
	void theManagerDeletesAnAnnouncement() throws Exception {
		ClubAnnouncement announcement = saved("Cancelled", 1);
		remove(club.getId(), announcement.getId(), managerToken).andExpect(status().isNoContent());

		assertThat(announcements.findById(announcement.getId())).isEmpty();
		list(club.getId(), "", studentToken).andExpect(jsonPath("$.content", hasSize(0)));
		remove(club.getId(), announcement.getId(), managerToken).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	@Test
	void onlyTheClubsManagerEditsOrDeletesAnnouncements() throws Exception {
		ClubAnnouncement announcement = saved("Meeting", 1);
		for (String token : new String[] { otherManagerToken, studentToken, adminToken }) {
			edit(club.getId(), announcement.getId(), body("Hacked", "x"), token).andExpect(status().isForbidden());
			remove(club.getId(), announcement.getId(), token).andExpect(status().isForbidden());
		}
		assertThat(announcements.findById(announcement.getId()).orElseThrow().getTitle()).isEqualTo("Meeting");
	}

	@Test
	void anAnnouncementIsChangedOnlyThroughItsOwnClub() throws Exception {
		ClubAnnouncement announcement = saved("Meeting", 1);
		Club chess = clubs.findAll().stream().filter((c) -> c.getName().equals("Chess Club")).findFirst().orElseThrow();
		// The Chess Club's manager cannot reach a Robotics announcement through their own club's address.
		edit(chess.getId(), announcement.getId(), body("Hacked", "x"), otherManagerToken).andExpect(status().isNotFound());
		remove(chess.getId(), announcement.getId(), otherManagerToken).andExpect(status().isNotFound());
		assertThat(announcements.findById(announcement.getId())).isPresent();
	}

	@Test
	void unknownOrNonNumericIdsAreNotFound() throws Exception {
		list(999_999, "", studentToken).andExpect(status().isNotFound());
		list("abc", "", studentToken).andExpect(status().isNotFound());
		postAnnouncement(999_999, body("Hi", "x"), managerToken).andExpect(status().isNotFound());
		edit(club.getId(), 999_999, body("Hi", "x"), managerToken).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.detail").value("This announcement could not be found. It may have been removed."));
		remove(club.getId(), "abc", managerToken).andExpect(status().isNotFound());
	}

	@Test
	void deletingAClubDeletesItsAnnouncements() throws Exception {
		saved("Meeting", 1);
		mvc.perform(delete("/api/clubs/" + club.getId()).header("Authorization", adminToken))
			.andExpect(status().isNoContent());
		assertThat(announcements.count()).isZero();
	}

	@Test
	void needsSigningIn() throws Exception {
		mvc.perform(get("/api/clubs/" + club.getId() + "/announcements")).andExpect(status().isUnauthorized());
		postAnnouncement(club.getId(), "{}", null).andExpect(status().isUnauthorized());
	}

}
