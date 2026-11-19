package com.deardiary.account.api;

import com.deardiary.account.application.CurrentAccountService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/profiles")
class PublicProfileController {
	private final CurrentAccountService accounts;
	PublicProfileController(CurrentAccountService accounts) { this.accounts = accounts; }

	@GetMapping("/{publicId}")
	Profile profile(@PathVariable String publicId) {
		var account = accounts.findByPublicId(publicId)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		return new Profile(account.publicId(), account.nickname(), account.acceptsMessages());
	}

	record Profile(String publicId, String nickname, boolean acceptsMessages) {}
}
