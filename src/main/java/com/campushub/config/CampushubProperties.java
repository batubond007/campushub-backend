package com.campushub.config;

import java.time.Duration;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * All {@code campushub.*} settings (see application.properties). On the server they are overridden through
 * environment variables in {@code /opt/campushub/app.env}, e.g. {@code CAMPUSHUB_JWT_SECRET}.
 *
 * @param allowedDomains e-mail domains that may sign up; exact match only (no subdomains)
 * @param developerAdminEmails COD-133: e-mail addresses whose verified accounts get the Developer Admin role
 * ({@code APP_DEVELOPER_ADMIN_EMAILS}, comma-separated; empty by default, never in the repository)
 */
@ConfigurationProperties("campushub")
public record CampushubProperties(@DefaultValue Jwt jwt, @DefaultValue("metu.edu.tr") List<String> allowedDomains,
		@DefaultValue Otp otp, @DefaultValue Mail mail, @DefaultValue DemoData demoData, @DefaultValue Auth auth,
		@DefaultValue List<String> developerAdminEmails) {

	/**
	 * Sessions (US-03): a short-lived access token in the response body, and a long-lived refresh token in an
	 * httpOnly cookie that JavaScript cannot read.
	 *
	 * @param refreshTokenTtl how long a session lasts without logging in again
	 * @param refreshCookie the cookie that carries the refresh token
	 */
	public record Auth(@DefaultValue("7d") Duration refreshTokenTtl, @DefaultValue RefreshCookie refreshCookie) {
	}

	/**
	 * @param secure only send the cookie over HTTPS. Must stay {@code false} while the site is served over plain
	 * HTTP (browsers drop Secure cookies there, so every reload would log the student out); turn on with HTTPS.
	 */
	public record RefreshCookie(@DefaultValue("campushub_refresh") String name, @DefaultValue("/api/auth") String path,
			@DefaultValue("false") boolean secure) {
	}

	/**
	 * @param secret HMAC key for signing access tokens (HS256), at least 32 bytes; set {@code CAMPUSHUB_JWT_SECRET} in production
	 * @param accessTokenTtl how long an access token works
	 */
	public record Jwt(String secret, @DefaultValue("15m") Duration accessTokenTtl) {
	}

	/**
	 * E-mail verification codes (US-02).
	 *
	 * @param fixedCode when set (e.g. {@code 123456}), every code is this value, so the app can be tried without
	 * e-mail; leave empty to use random codes
	 * @param ttl how long a code works
	 * @param maxAttempts wrong tries before a new code is needed
	 * @param resendCooldown minimum time between two codes for the same account
	 */
	public record Otp(@Nullable String fixedCode, @DefaultValue("10m") Duration ttl, @DefaultValue("5") int maxAttempts,
			@DefaultValue("60s") Duration resendCooldown) {

		public boolean hasFixedCode() {
			return fixedCode != null && !fixedCode.isBlank();
		}

	}

	/**
	 * Sending e-mail over SMTP (server settings are {@code spring.mail.*}).
	 *
	 * @param enabled send verification codes by e-mail; when off they are only written to the log
	 * @param from sender address, must be a verified sender in Brevo
	 * @param fromName name shown as the sender
	 */
	public record Mail(@DefaultValue("false") boolean enabled, @Nullable String from,
			@DefaultValue("CampusHub") String fromName) {
	}

	/** @param enabled create the ready-made demo accounts (and later demo events) on start-up */
	public record DemoData(@DefaultValue("false") boolean enabled) {
	}

}
