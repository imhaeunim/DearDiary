package com.deardiary.auth.api;

import com.deardiary.auth.application.SignUpService;
import com.deardiary.auth.domain.SignUpCommand;
import com.deardiary.auth.domain.SignedUpAccount;

import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/signup")
class SignUpController {

	private final SignUpService signUpService;

	SignUpController(SignUpService signUpService) {
		this.signUpService = signUpService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	Response signUp(@Valid @RequestBody Request request) {
		SignedUpAccount account = signUpService.signUp(new SignUpCommand(
			request.loginId(),
			request.password(),
			request.nickname(),
			request.phoneNumber()
		));
		return Response.from(account);
	}

	record Request(
		@NotBlank
		@Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9._-]{3,29}$")
		String loginId,
		@NotBlank
		@Size(min = 8, max = 64)
		String password,
		@NotBlank
		@Size(max = 30)
		String nickname,
		@NotBlank
		String phoneNumber
	) {
	}

	record Response(UUID id, String loginId, String nickname, String phoneNumber, String role) {

		static Response from(SignedUpAccount account) {
			return new Response(
				account.id(),
				account.loginId(),
				account.nickname(),
				account.phoneNumber(),
				account.role()
			);
		}
	}
}
