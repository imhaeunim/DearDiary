package com.deardiary.account.api;

import java.util.UUID;

import com.deardiary.account.application.CurrentAccountService;
import com.deardiary.account.domain.Account;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/me")
public class AccountController {

	private final CurrentAccountService currentAccountService;

	public AccountController(CurrentAccountService currentAccountService) {
		this.currentAccountService = currentAccountService;
	}

	@GetMapping
	Response getCurrentAccount(@AuthenticationPrincipal UUID userId) {
		return currentAccountService.findActiveAccount(userId)
			.map(Response::from)
			.orElseThrow(() -> new ResponseStatusException(
				HttpStatus.UNAUTHORIZED,
				"The authenticated account is not active"
			));
	}

	@PutMapping("/public-id")
	PublicIdResponse setPublicId(@AuthenticationPrincipal UUID userId, @RequestBody PublicIdRequest request) {
		var account = currentAccountService.setPublicId(userId, request.publicId());
		return new PublicIdResponse(account.publicId(), account.nickname());
	}

	record PublicIdRequest(String publicId) {}
	record PublicIdResponse(String publicId, String nickname) {}
	record Response(UUID id, String nickname, String role, boolean acceptsMessages, String publicId) {

		static Response from(Account account) {
			return new Response(
				account.id(),
				account.nickname(),
				account.role(),
				account.acceptsMessages(),
				account.publicId()
			);
		}
	}
}
