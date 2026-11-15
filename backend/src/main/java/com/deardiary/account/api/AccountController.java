package com.deardiary.account.api;

import java.util.UUID;

import com.deardiary.account.application.CurrentAccountService;
import com.deardiary.account.domain.Account;
import com.deardiary.account.application.AccountSettingsService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
	private final AccountSettingsService settings;

	public AccountController(CurrentAccountService currentAccountService, AccountSettingsService settings) {
		this.currentAccountService = currentAccountService;
		this.settings = settings;
	}

	@GetMapping("/settings")
	AccountSettingsService.Settings settings(@AuthenticationPrincipal UUID userId) { return settings.get(userId); }

	@PutMapping("/settings")
	AccountSettingsService.Settings updateSettings(@AuthenticationPrincipal UUID userId, @Valid @RequestBody SettingsRequest request) {
		return settings.update(userId, request.nickname(), request.acceptsMessages());
	}

	@PutMapping("/password")
	ResponseEntity<Void> changePassword(@AuthenticationPrincipal UUID userId, @Valid @RequestBody PasswordRequest request) {
		settings.changePassword(userId, request.currentPassword(), request.newPassword());
		return ResponseEntity.noContent().build();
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
	record SettingsRequest(@NotBlank @Size(max = 30) String nickname, @NotNull Boolean acceptsMessages) {}
	record PasswordRequest(@NotBlank @Size(max = 64) String currentPassword, @NotBlank @Size(min = 8, max = 64) String newPassword) {}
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
