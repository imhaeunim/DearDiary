package com.deardiary.auth.api;

import java.util.List;
import java.util.UUID;

import com.deardiary.auth.application.LoginService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class LoginController {
	private final LoginService loginService;
	private final SecurityContextRepository contextRepository = new HttpSessionSecurityContextRepository();

	LoginController(LoginService loginService) {
		this.loginService = loginService;
	}

	@GetMapping("/api/csrf")
	CsrfResponse csrf(CsrfToken token) {
		return new CsrfResponse(token.getHeaderName(), token.getToken());
	}

	@PostMapping("/api/auth/login")
	LoginResponse login(@Valid @RequestBody LoginRequest input, HttpServletRequest request, HttpServletResponse response) {
		var account = loginService.authenticate(input.loginId(), input.password())
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));

		if (request.getSession(false) != null) {
			request.changeSessionId();
		}
		new HttpSessionCsrfTokenRepository().saveToken(null, request, response);
		var context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
			account.id(), null, List.of(new SimpleGrantedAuthority("ROLE_" + account.role()))));
		SecurityContextHolder.setContext(context);
		contextRepository.saveContext(context, request, response);
		return new LoginResponse(account.id(), account.nickname(), account.role(), account.acceptsMessages());
	}

	record LoginRequest(@NotBlank String loginId, @NotBlank String password) {}
	record LoginResponse(UUID id, String nickname, String role, boolean acceptsMessages) {}
	record CsrfResponse(String headerName, String token) {}
}
