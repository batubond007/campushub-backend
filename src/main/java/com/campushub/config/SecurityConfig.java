package com.campushub.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.expression.method.DefaultMethodSecurityExpressionHandler;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.campushub.exception.Problems;

/**
 * Stateless API security:
 * <ul>
 * <li>Signed-in calls carry {@code Authorization: Bearer <access token>} (a JWT, see {@link JwtConfig}).</li>
 * <li>{@code /api/auth/**} is open: sign-up, verification, log-in, refresh and log-out work without an access
 * token (refresh and log-out use the httpOnly refresh cookie instead).</li>
 * <li>CSRF protection is off: there is no session cookie, and the refresh cookie is {@code SameSite=Strict}
 * on a same-origin API, so other sites cannot make the browser send it.</li>
 * <li>Role checks use {@code @PreAuthorize}; the JWT's {@code role} claim becomes {@code ROLE_<role>}.</li>
 * <li>COD-133: DEVELOPER_ADMIN passes every role check ({@link #roleHierarchy()}), per URL and per method.</li>
 * <li>401 and 403 answers are Problem Details bodies like every other error.</li>
 * </ul>
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

	@Bean
	SecurityFilterChain apiSecurity(HttpSecurity http, AuthenticationEntryPoint entryPoint,
			AccessDeniedHandler accessDeniedHandler) throws Exception {
		http.csrf(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.formLogin(AbstractHttpConfigurer::disable)
			.logout(AbstractHttpConfigurer::disable)
			.sessionManagement((session) -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests((requests) -> requests
				.requestMatchers("/api/auth/**", "/api/hello", "/actuator/health", "/error").permitAll()
				// Checked here (before the body is read and validated) and again with @PreAuthorize in EventService.
				.requestMatchers(HttpMethod.POST, "/api/events").hasRole("UNIVERSITY_ADMIN")
				// COD-159: a Club Manager may edit and delete their own club's events; EventService checks the club.
				.requestMatchers(HttpMethod.PUT, "/api/events/*").hasAnyRole("UNIVERSITY_ADMIN", "CLUB_MANAGER")
				.requestMatchers(HttpMethod.DELETE, "/api/events/*").hasAnyRole("UNIVERSITY_ADMIN", "CLUB_MANAGER")
				.requestMatchers(HttpMethod.POST, "/api/clubs").hasRole("UNIVERSITY_ADMIN")
				.requestMatchers(HttpMethod.GET, "/api/clubs/manager-candidates").hasRole("UNIVERSITY_ADMIN")
				.requestMatchers(HttpMethod.PUT, "/api/clubs/*/manager").hasRole("UNIVERSITY_ADMIN")
				// COD-16: the club's own Club Manager may edit it too; ClubService checks that it is their club.
				.requestMatchers(HttpMethod.PUT, "/api/clubs/*").hasAnyRole("UNIVERSITY_ADMIN", "CLUB_MANAGER")
				// COD-16: announcements are written by Club Managers; ClubAnnouncementService checks the club.
				.requestMatchers(HttpMethod.POST, "/api/clubs/*/announcements").hasRole("CLUB_MANAGER")
				.requestMatchers(HttpMethod.PUT, "/api/clubs/*/announcements/*").hasRole("CLUB_MANAGER")
				.requestMatchers(HttpMethod.DELETE, "/api/clubs/*/announcements/*").hasRole("CLUB_MANAGER")
				// COD-17: club events are created by Club Managers; EventService checks that it is their club.
				.requestMatchers(HttpMethod.POST, "/api/clubs/*/events").hasRole("CLUB_MANAGER")
				.requestMatchers(HttpMethod.DELETE, "/api/clubs/*").hasRole("UNIVERSITY_ADMIN")
				// COD-23 (US-15): students (and Club Managers) create listings; checked again in ListingService.
				// Closing is checked there too: only the listing's owner may close it.
				.requestMatchers(HttpMethod.POST, "/api/listings").hasAnyRole("STUDENT", "CLUB_MANAGER")
				// COD-13 (US-05): user and role management; checked again with @PreAuthorize in UserManagementService.
				.requestMatchers("/api/users", "/api/users/**").hasRole("SYSTEM_ADMIN")
				.anyRequest().authenticated())
			.oauth2ResourceServer((oauth2) -> oauth2
				.jwt((jwt) -> jwt.jwtAuthenticationConverter(roleClaimConverter()))
				.authenticationEntryPoint(entryPoint)
				.accessDeniedHandler(accessDeniedHandler))
			.exceptionHandling((exceptions) -> exceptions
				.authenticationEntryPoint(entryPoint)
				.accessDeniedHandler(accessDeniedHandler));
		return http.build();
	}

	/**
	 * COD-133 (AC-03): a Developer Admin can do everything a Student, Club Manager, University Admin and System Admin
	 * can. Used by the per-URL rules above and, through {@link #methodSecurityExpressionHandler}, by
	 * {@code @PreAuthorize}. Every other role only has itself.
	 */
	@Bean
	static RoleHierarchy roleHierarchy() {
		return RoleHierarchyImpl.withDefaultRolePrefix()
			.role("DEVELOPER_ADMIN")
			.implies("SYSTEM_ADMIN", "UNIVERSITY_ADMIN", "CLUB_MANAGER", "STUDENT")
			.build();
	}

	@Bean
	static MethodSecurityExpressionHandler methodSecurityExpressionHandler(RoleHierarchy roleHierarchy) {
		DefaultMethodSecurityExpressionHandler handler = new DefaultMethodSecurityExpressionHandler();
		handler.setRoleHierarchy(roleHierarchy);
		return handler;
	}

	/**
	 * Hands security errors to the same {@code @RestControllerAdvice} as all other errors, so 401 / 403 are
	 * Problem Details with {@code code} UNAUTHENTICATED / FORBIDDEN.
	 */
	@Bean
	AuthenticationEntryPoint problemAuthenticationEntryPoint(
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
		return (request, response, ex) -> resolver.resolveException(request, response, null, Problems.unauthenticated());
	}

	@Bean
	AccessDeniedHandler problemAccessDeniedHandler(
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
		return (request, response, ex) -> resolver.resolveException(request, response, null, Problems.forbidden());
	}

	private static JwtAuthenticationConverter roleClaimConverter() {
		JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
		authorities.setAuthoritiesClaimName("role");
		authorities.setAuthorityPrefix("ROLE_");
		JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
		converter.setJwtGrantedAuthoritiesConverter(authorities);
		return converter;
	}

}
