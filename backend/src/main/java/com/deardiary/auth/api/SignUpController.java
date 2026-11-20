package com.deardiary.auth.api;

import com.deardiary.auth.application.SignUpService;
import com.deardiary.auth.domain.SignUpCommand;
import com.deardiary.auth.domain.SignedUpAccount;

import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Null;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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
			request.phoneNumber(),
			request.publicId()
		));
		return Response.from(account);
	}

	@GetMapping("/suggestion")
	Suggestion suggestPublicId() {
		return new Suggestion(signUpService.suggestPublicId());
	}

	@GetMapping("/availability")
	Availability availability(@RequestParam String type, @RequestParam String value) {
		return new Availability(switch (type) {
			case "loginId" -> signUpService.loginIdAvailable(value);
			case "publicId" -> signUpService.publicIdAvailable(value);
			default -> throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST);
		});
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
		@Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9._-]{3,29}$")
		String publicId,
		@Null
		String phoneNumber
	) {
	}

	record Suggestion(String publicId) {}
	record Availability(boolean available) {}

	record Response(UUID id, String loginId, String nickname, String role) {

		static Response from(SignedUpAccount account) {
			return new Response(
				account.id(),
				account.loginId(),
				account.nickname(),
				account.role()
			);
		}
	}
}
