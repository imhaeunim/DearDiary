package com.deardiary.auth.api;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AuthProvidersController {
	private final boolean kakaoEnabled;

	AuthProvidersController(@Value("${kakao.enabled:false}") boolean kakaoEnabled) {
		this.kakaoEnabled = kakaoEnabled;
	}

	@GetMapping("/api/auth/providers")
	Providers providers() { return new Providers(kakaoEnabled); }

	record Providers(boolean kakao) {}
}
