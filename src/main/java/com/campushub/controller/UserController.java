package com.campushub.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import com.campushub.dto.ChangeRoleRequest;
import com.campushub.dto.ChangeStatusRequest;
import com.campushub.dto.PageResponse;
import com.campushub.dto.UserAccount;
import com.campushub.security.CurrentUser;
import com.campushub.service.UserManagementService;

/**
 * {@code /api/users}: user and role management (COD-13 / US-05), for System Admins and Developer Admins (COD-133);
 * everyone else gets 403 FORBIDDEN. The rules are in {@link UserManagementService}.
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

	private final UserManagementService users;

	public UserController(UserManagementService users) {
		this.users = users;
	}

	/**
	 * Accounts whose name or e-mail contains {@code q} (empty = all), A to Z by name. Paging like
	 * {@code GET /api/clubs}: {@code page} from 0, {@code size} 1–50 (defaults 0 and 20).
	 */
	@GetMapping
	public PageResponse<UserAccount> list(@RequestParam(defaultValue = "") String q,
			@RequestParam(defaultValue = "0") @Min(value = 0, message = "page must be a whole number, 0 or more.") int page,
			@RequestParam(defaultValue = "20") @Min(value = 1, message = "size must be a whole number from 1 to 50.")
			@Max(value = EventController.MAX_PAGE_SIZE, message = "size must be a whole number from 1 to 50.") int size) {
		return users.list(q, page, size);
	}

	/**
	 * New role: STUDENT, UNIVERSITY_ADMIN or SYSTEM_ADMIN. Errors: 404 NOT_FOUND, VALIDATION_FAILED with
	 * fieldErrors.role, 409 CANNOT_CHANGE_OWN_ACCOUNT, DEVELOPER_ADMIN_ACCOUNT, ACCOUNT_NOT_VERIFIED, USER_MANAGES_CLUB.
	 */
	@PutMapping("/{id}/role")
	public UserAccount changeRole(@AuthenticationPrincipal Jwt jwt, @PathVariable String id,
			@Valid @RequestBody ChangeRoleRequest request) {
		return users.changeRole(CurrentUser.id(jwt), userId(id), request.role());
	}

	/**
	 * DISABLED, or ACTIVE to enable the account again. Errors: 404 NOT_FOUND, VALIDATION_FAILED with
	 * fieldErrors.status, 409 CANNOT_CHANGE_OWN_ACCOUNT, DEVELOPER_ADMIN_ACCOUNT, ACCOUNT_NOT_VERIFIED.
	 */
	@PutMapping("/{id}/status")
	public UserAccount changeStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable String id,
			@Valid @RequestBody ChangeStatusRequest request) {
		return users.changeStatus(CurrentUser.id(jwt), userId(id), request.status());
	}

	/** A non-numeric id ({@code /api/users/abc/role}) cannot exist, so it is a 404, not a 400. */
	private static long userId(String id) {
		try {
			return Long.parseLong(id);
		}
		catch (NumberFormatException ex) {
			throw UserManagementService.notFound();
		}
	}

}
