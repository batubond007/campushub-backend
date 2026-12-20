package com.campushub.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.campushub.config.CampushubProperties;
import com.campushub.model.Role;
import com.campushub.model.User;
import com.campushub.security.DeveloperAdmins;

/**
 * Issues access tokens: JWTs with {@code sub} = user id, {@code email}, {@code role}, valid 15 minutes.
 * They are checked without the database (see SecurityConfig), which is why they are short-lived.
 * The role is the one the user acts with ({@link DeveloperAdmins#roleOf}): DEVELOPER_ADMIN for the listed addresses.
 */
@Service
public class AccessTokenService {

	/** @param role the role in the token (COD-133: may be DEVELOPER_ADMIN, which is not the stored role) */
	public record AccessToken(String value, Instant expiresAt, Role role) {
	}

	private final JwtEncoder encoder;

	private final Duration ttl;

	private final Clock clock;

	private final DeveloperAdmins developerAdmins;

	public AccessTokenService(JwtEncoder encoder, CampushubProperties properties, Clock clock,
			DeveloperAdmins developerAdmins) {
		this.encoder = encoder;
		this.ttl = properties.jwt().accessTokenTtl();
		this.clock = clock;
		this.developerAdmins = developerAdmins;
	}

	public AccessToken issue(User user) {
		Instant now = clock.instant();
		Instant expiresAt = now.plus(ttl);
		Role role = developerAdmins.roleOf(user);
		JwtClaimsSet claims = JwtClaimsSet.builder()
			// A unique id per token: two tokens issued in the same second are still different.
			.id(UUID.randomUUID().toString())
			.subject(user.getId().toString())
			.claim("email", user.getEmail())
			.claim("role", role.name())
			.issuedAt(now)
			.expiresAt(expiresAt)
			.build();
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		return new AccessToken(encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue(), expiresAt, role);
	}

}
