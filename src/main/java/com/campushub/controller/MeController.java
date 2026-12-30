package com.campushub.controller;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.campushub.dto.ClubSummary;
import com.campushub.dto.Profile;
import com.campushub.exception.Problems;
import com.campushub.model.AccountStatus;
import com.campushub.repository.UserRepository;
import com.campushub.security.CurrentUser;
import com.campushub.security.DeveloperAdmins;
import com.campushub.service.ClubService;

/** {@code /api/me}: the signed-in user's own profile and clubs (needs an access token). */
@RestController
public class MeController {

	private final UserRepository users;

	private final ClubService clubs;

	private final DeveloperAdmins developerAdmins;

	public MeController(UserRepository users, ClubService clubs, DeveloperAdmins developerAdmins) {
		this.users = users;
		this.clubs = clubs;
		this.developerAdmins = developerAdmins;
	}

	/** 401 UNAUTHENTICATED also when the account was removed or is no longer active. */
	@GetMapping("/api/me")
	public Profile me(@AuthenticationPrincipal Jwt jwt) {
		return users.findById(CurrentUser.id(jwt))
			.filter((user) -> user.getStatus() == AccountStatus.ACTIVE)
			.map((user) -> Profile.of(user, developerAdmins.roleOf(user)))
			.orElseThrow(Problems::unauthenticated);
	}

	/** COD-119: the clubs the signed-in user manages as Club Manager; an empty list for everyone else. */
	@GetMapping("/api/me/clubs")
	public List<ClubSummary> myClubs(@AuthenticationPrincipal Jwt jwt) {
		return clubs.managedBy(CurrentUser.id(jwt));
	}

	/** COD-158 / US-27: the clubs the signed-in user has joined, A to Z ("My clubs"); an empty list when none. */
	@GetMapping("/api/me/joined-clubs")
	public List<ClubSummary> joinedClubs(@AuthenticationPrincipal Jwt jwt) {
		return clubs.joinedBy(CurrentUser.id(jwt));
	}

}
