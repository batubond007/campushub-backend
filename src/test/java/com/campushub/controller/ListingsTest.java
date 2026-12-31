package com.campushub.controller;

import static com.campushub.support.TestTokens.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.campushub.model.AccountStatus;
import com.campushub.model.Listing;
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.repository.ListingRepository;
import com.campushub.repository.UserRepository;
import com.campushub.service.AccessTokenService;

/**
 * COD-23 (US-15): POST /api/listings and POST /api/listings/{id}/close. COD-24 (US-16): GET /api/listings (open
 * listings, newest first, searched by keyword) and GET /api/listings/{id}.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ListingsTest {

	@Autowired
	private MockMvc mvc;

	@Autowired
	private ListingRepository listings;

	@Autowired
	private UserRepository users;

	@Autowired
	private AccessTokenService tokens;

	private String studentToken;

	@BeforeEach
	void setUp() {
		listings.deleteAll();
		studentToken = token(user(Role.STUDENT, "Ayşe Yılmaz"));
	}

	private User user(Role role, String name) {
		String email = "u-" + UUID.randomUUID() + "@metu.edu.tr";
		return users.save(new User(email, "x", name, role, AccountStatus.ACTIVE, Instant.now()));
	}

	private String token(User user) {
		return bearer(tokens.issue(user).value());
	}

	/** The title and description get spaces around them, which are trimmed. */
	private ResultActions create(String type, String title, String description, String token) throws Exception {
		String body = """
				{"type": "%s", "title": " %s ", "description": " %s "}""".formatted(type, title, description);
		return send(body, token);
	}

	private ResultActions send(String body, String token) throws Exception {
		return mvc.perform(post("/api/listings").header("Authorization", token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	private long createdId(String type, String title, String description) throws Exception {
		String json = create(type, title, description, studentToken).andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return Long.parseLong(json.replaceAll("(?s).*?\"id\":(\\d+).*", "$1"));
	}

	private ResultActions close(long id, String token) throws Exception {
		return mvc.perform(post("/api/listings/" + id + "/close").header("Authorization", token));
	}

	private ResultActions search(String text) throws Exception {
		return mvc.perform(get("/api/listings").param("q", text).header("Authorization", studentToken));
	}

	// COD-23 (US-15)

	@Test
	void aStudentCreatesAListing() throws Exception {
		create("SECOND_HAND", "Calculus textbook", "Thomas' Calculus, 14th edition", studentToken)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").isNumber())
			.andExpect(jsonPath("$.type").value("SECOND_HAND"))
			.andExpect(jsonPath("$.title").value("Calculus textbook"))
			.andExpect(jsonPath("$.description").value("Thomas' Calculus, 14th edition"))
			.andExpect(jsonPath("$.ownerName").value("Ayşe Yılmaz"))
			.andExpect(jsonPath("$.createdAt").isString())
			.andExpect(jsonPath("$.closed").value(false))
			.andExpect(jsonPath("$.closedAt").value(nullValue()))
			.andExpect(jsonPath("$.mine").value(true));

		Listing saved = listings.findAll().getFirst();
		assertThat(saved.getTitle()).isEqualTo("Calculus textbook");
		assertThat(saved.isClosed()).isFalse();
	}

	@Test
	void lostAndFoundListingsToo() throws Exception {
		create("LOST", "Blue umbrella", "Left in room B-204", studentToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.type").value("LOST"));
		create("FOUND", "Student card", "Found at the cafeteria", studentToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.type").value("FOUND"));
		assertThat(listings.count()).isEqualTo(2);
	}

	@Test
	void typeTitleAndDescriptionAreRequired() throws Exception {
		// AC-01
		send("""
				{"title": " ", "description": ""}""", studentToken).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.fieldErrors.type").value("Type is required."))
			.andExpect(jsonPath("$.fieldErrors.title").value("Title is required."))
			.andExpect(jsonPath("$.fieldErrors.description").value("Description is required."));
		assertThat(listings.count()).isZero();
	}

	@Test
	void theTypeIsSecondHandLostOrFound() throws Exception {
		create("CAR", "Old bicycle", "Needs new tyres", studentToken).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors.type").value("Type must be second-hand, lost or found."));
		create("", "Old bicycle", "Needs new tyres", studentToken).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors.type").value("Type must be second-hand, lost or found."));
		create("second_hand", "Old bicycle", "Needs new tyres", studentToken).andExpect(status().isBadRequest());
		assertThat(listings.count()).isZero();
	}

	@Test
	void titleAndDescriptionHaveAMaximumLength() throws Exception {
		String atTheLimit = """
				{"type": "SECOND_HAND", "title": "%s", "description": "%s"}""".formatted("t".repeat(100), "d".repeat(1000));
		send(atTheLimit, studentToken).andExpect(status().isOk());

		String overTheLimit = """
				{"type": "SECOND_HAND", "title": "%s", "description": "%s"}""".formatted("t".repeat(101), "d".repeat(1001));
		send(overTheLimit, studentToken).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors.title").value("Title can be at most 100 characters."))
			.andExpect(jsonPath("$.fieldErrors.description").value("Description can be at most 1000 characters."));
		assertThat(listings.count()).isEqualTo(1);
	}

	@Test
	void studentsAndClubManagersCreateListingsButAdminsCannot() throws Exception {
		create("FOUND", "Black scarf", "Found in the library", token(user(Role.CLUB_MANAGER, "Mert Aydın")))
			.andExpect(status().isOk());

		String adminToken = token(user(Role.UNIVERSITY_ADMIN, "Zeynep Demir"));
		create("FOUND", "Admins do not", "Not their kind of content", adminToken).andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		// Checked before the body: an admin gets 403 even for an empty one.
		send("{}", adminToken).andExpect(status().isForbidden());
		create("FOUND", "System admins neither", "Not theirs either", token(user(Role.SYSTEM_ADMIN, "Sys Admin")))
			.andExpect(status().isForbidden());
		mvc.perform(post("/api/listings").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isUnauthorized());

		assertThat(listings.count()).isEqualTo(1);
	}

	@Test
	void onlyTheOwnerClosesAListing() throws Exception {
		long id = createdId("SECOND_HAND", "Desk lamp", "Works well, white");

		// AC-02: nobody else, not even an admin.
		close(id, token(user(Role.STUDENT, "Burak Çelik"))).andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		close(id, token(user(Role.UNIVERSITY_ADMIN, "Zeynep Demir"))).andExpect(status().isForbidden());
		assertThat(listings.findById(id).orElseThrow().isClosed()).isFalse();

		close(id, studentToken).andExpect(status().isOk())
			.andExpect(jsonPath("$.closed").value(true))
			.andExpect(jsonPath("$.closedAt").isString())
			.andExpect(jsonPath("$.mine").value(true));
		Instant closedAt = listings.findById(id).orElseThrow().getClosedAt();
		assertThat(closedAt).isNotNull();

		// Closing again changes nothing.
		close(id, studentToken).andExpect(status().isOk()).andExpect(jsonPath("$.closed").value(true));
		assertThat(listings.findById(id).orElseThrow().getClosedAt()).isEqualTo(closedAt);
	}

	@Test
	void theListingPageShowsWhetherItIsMineAndWhetherItIsClosed() throws Exception {
		long id = createdId("LOST", "Grey backpack", "Lost on the ring bus");
		String otherToken = token(user(Role.STUDENT, "Burak Çelik"));

		mvc.perform(get("/api/listings/" + id).header("Authorization", studentToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.title").value("Grey backpack"))
			.andExpect(jsonPath("$.mine").value(true));
		mvc.perform(get("/api/listings/" + id).header("Authorization", otherToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.ownerName").value("Ayşe Yılmaz"))
			.andExpect(jsonPath("$.mine").value(false))
			.andExpect(jsonPath("$.closed").value(false));

		// A closed listing is no longer in the list, but its page still opens and says it is closed.
		close(id, studentToken).andExpect(status().isOk());
		mvc.perform(get("/api/listings/" + id).header("Authorization", otherToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.closed").value(true));
	}

	@Test
	void unknownListingIsNotFoundAndSigningInIsNeeded() throws Exception {
		mvc.perform(get("/api/listings/999999").header("Authorization", studentToken))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		mvc.perform(get("/api/listings/abc").header("Authorization", studentToken)).andExpect(status().isNotFound());
		close(999999, studentToken).andExpect(status().isNotFound());

		mvc.perform(get("/api/listings")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/listings/1")).andExpect(status().isUnauthorized());
		mvc.perform(post("/api/listings/1/close")).andExpect(status().isUnauthorized());
	}

	// COD-24 (US-16)

	@Test
	void theListShowsOpenListingsNewestFirst() throws Exception {
		createdId("SECOND_HAND", "First", "The oldest one");
		long second = createdId("LOST", "Second", "The one in the middle");
		createdId("FOUND", "Third", "The newest one");
		close(second, studentToken).andExpect(status().isOk());

		// AC-01 newest first, AC-03 the closed one is not shown; every signed-in user sees the list.
		mvc.perform(get("/api/listings").header("Authorization", token(user(Role.UNIVERSITY_ADMIN, "Zeynep Demir"))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content", hasSize(2)))
			.andExpect(jsonPath("$.content[0].title").value("Third"))
			.andExpect(jsonPath("$.content[0].type").value("FOUND"))
			.andExpect(jsonPath("$.content[0].description").value("The newest one"))
			.andExpect(jsonPath("$.content[0].ownerName").value("Ayşe Yılmaz"))
			.andExpect(jsonPath("$.content[1].title").value("First"))
			.andExpect(jsonPath("$.totalElements").value(2));
	}

	@Test
	void theListIsPaged() throws Exception {
		createdId("SECOND_HAND", "First", "One");
		createdId("SECOND_HAND", "Second", "Two");
		createdId("SECOND_HAND", "Third", "Three");

		mvc.perform(get("/api/listings?page=0&size=2").header("Authorization", studentToken))
			.andExpect(jsonPath("$.content", hasSize(2)))
			.andExpect(jsonPath("$.content[0].title").value("Third"))
			.andExpect(jsonPath("$.totalElements").value(3))
			.andExpect(jsonPath("$.totalPages").value(2));
		mvc.perform(get("/api/listings?page=1&size=2").header("Authorization", studentToken))
			.andExpect(jsonPath("$.content", hasSize(1)))
			.andExpect(jsonPath("$.content[0].title").value("First"));
		mvc.perform(get("/api/listings?size=51").header("Authorization", studentToken))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors.size").exists());
	}

	@Test
	void listingsAreSearchedByKeywordInTheTitleOrDescription() throws Exception {
		createdId("SECOND_HAND", "Calculus textbook", "Thomas' Calculus, good condition");
		createdId("LOST", "Blue umbrella", "Lost near the Library");
		long closed = createdId("FOUND", "Library card", "Found at the cafeteria");
		close(closed, studentToken).andExpect(status().isOk());

		// AC-02: in the title or the description, ignoring case and the spaces around the text; AC-03: the closed
		// "Library card" is not found.
		search(" LIBRARY ").andExpect(status().isOk())
			.andExpect(jsonPath("$.content", hasSize(1)))
			.andExpect(jsonPath("$.content[0].title").value("Blue umbrella"));
		search("textbook").andExpect(jsonPath("$.content", hasSize(1)))
			.andExpect(jsonPath("$.content[0].title").value("Calculus textbook"));
		search("bicycle").andExpect(status().isOk())
			.andExpect(jsonPath("$.content", hasSize(0)))
			.andExpect(jsonPath("$.totalElements").value(0));
		// Empty text: every open listing.
		search("").andExpect(jsonPath("$.content", hasSize(2)));
	}

	@Test
	void theSearchTextHasAMaximumLength() throws Exception {
		search("s".repeat(100)).andExpect(status().isOk());
		search("s".repeat(101)).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.fieldErrors.q").value("The search text can be at most 100 characters."));
	}

}
