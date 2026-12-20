package com.campushub.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import com.campushub.dto.CreateStudyGroupRequest;
import com.campushub.dto.PageResponse;
import com.campushub.dto.StudyGroupDetail;
import com.campushub.dto.StudyGroupSummary;
import com.campushub.security.CurrentUser;
import com.campushub.service.StudyGroupService;

/**
 * COD-19 {@code /api/study-groups}: every signed-in user can list study groups and open one; students (and Club
 * Managers, who are students too) create them and become their first member.
 */
@RestController
@RequestMapping("/api/study-groups")
public class StudyGroupController {

	private final StudyGroupService groups;

	public StudyGroupController(StudyGroupService groups) {
		this.groups = groups;
	}

	/** Newest first. Same paging as {@code GET /api/events}: {@code page} from 0, {@code size} 1–50 (defaults 0 and 20). */
	@GetMapping
	public PageResponse<StudyGroupSummary> list(
			@RequestParam(defaultValue = "0") @Min(value = 0, message = "page must be a whole number, 0 or more.") int page,
			@RequestParam(defaultValue = "20") @Min(value = 1, message = "size must be a whole number from 1 to 50.")
			@Max(value = EventController.MAX_PAGE_SIZE, message = "size must be a whole number from 1 to 50.") int size) {
		return groups.list(page, size);
	}

	/**
	 * Students and Club Managers (403 FORBIDDEN otherwise). The creator becomes a member. Errors: VALIDATION_FAILED
	 * with fieldErrors {@code name}, {@code course}, {@code description}.
	 */
	@PostMapping
	public StudyGroupDetail create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateStudyGroupRequest request) {
		return groups.create(CurrentUser.id(jwt), request);
	}

	/** One study group; every signed-in user. 404 NOT_FOUND when it does not exist (also for a non-numeric id). */
	@GetMapping("/{id}")
	public StudyGroupDetail get(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
		return groups.get(groupId(id), CurrentUser.id(jwt));
	}

	/** A non-numeric id ({@code /api/study-groups/abc}) cannot exist, so it is a 404, not a 400. */
	private static long groupId(String id) {
		try {
			return Long.parseLong(id);
		}
		catch (NumberFormatException ex) {
			throw StudyGroupService.notFound();
		}
	}

}
