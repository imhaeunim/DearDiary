package com.deardiary.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

@Configuration
public class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http,
		ObjectProvider<ClientRegistrationRepository> registrations,
		ObjectProvider<HttpSessionOAuth2AuthorizedClientRepository> authorizedClients,
		ObjectProvider<AuthenticationSuccessHandler> kakaoSuccessHandler,
		ObjectProvider<AuthenticationFailureHandler> kakaoFailureHandler) throws Exception {
		http.authorizeHttpRequests(authorize -> authorize
			.requestMatchers("/error", "/actuator/health", "/actuator/health/**").permitAll()
			.requestMatchers(HttpMethod.GET, "/api/profiles/*").permitAll()
			.requestMatchers(HttpMethod.GET, "/api/profiles/*/album", "/api/profiles/*/album/*/image").permitAll()
			.requestMatchers(HttpMethod.POST, "/api/messages/public").permitAll()
			.requestMatchers("/api/auth/signup", "/api/auth/signup/suggestion", "/api/auth/signup/availability", "/api/auth/login", "/api/auth/providers", "/api/csrf").permitAll()
			.requestMatchers("/oauth2/**", "/login/oauth2/**").permitAll()
			.anyRequest().authenticated())
			.csrf(csrf -> csrf.ignoringRequestMatchers("/api/auth/signup", "/api/messages/public"))
			.logout(logout -> logout.logoutUrl("/api/logout")
				.logoutSuccessHandler((request, response, authentication) -> response.setStatus(HttpStatus.NO_CONTENT.value())))
			.exceptionHandling(exceptions -> exceptions
				.authenticationEntryPoint(apiAuthenticationEntryPoint()).accessDeniedHandler(apiAccessDeniedHandler()));

		if (registrations.getIfAvailable() != null) {
			http.oauth2Login(oauth -> oauth.clientRegistrationRepository(registrations.getObject())
				.authorizedClientRepository(authorizedClients.getObject())
				.successHandler(kakaoSuccessHandler.getObject())
				.failureHandler(kakaoFailureHandler.getObject()));
		}
		return http.build();
	}

	@Bean
	AuthenticationEntryPoint apiAuthenticationEntryPoint() {
		return (request, response, exception) -> writeError(response, HttpStatus.UNAUTHORIZED);
	}

	@Bean
	AccessDeniedHandler apiAccessDeniedHandler() {
		return (request, response, exception) -> writeError(response, HttpStatus.FORBIDDEN);
	}

	private void writeError(jakarta.servlet.http.HttpServletResponse response, HttpStatus status) throws java.io.IOException {
		var error = com.deardiary.common.api.ApiError.forStatus(status.value());
		response.setStatus(status.value());
		response.setContentType("application/json");
		response.setCharacterEncoding("UTF-8");
		response.getWriter().write("{\"code\":\"" + error.code() + "\",\"message\":\"" + error.message() + "\"}");
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}
}

