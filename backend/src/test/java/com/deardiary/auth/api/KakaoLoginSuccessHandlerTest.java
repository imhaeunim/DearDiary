package com.deardiary.auth.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.deardiary.account.domain.Account;
import com.deardiary.auth.application.KakaoAccountService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.user.OAuth2User;

class KakaoLoginSuccessHandlerTest {
	private final KakaoAccountService accounts = mock(KakaoAccountService.class);
	private final HttpSessionOAuth2AuthorizedClientRepository clients = mock(HttpSessionOAuth2AuthorizedClientRepository.class);
	private final KakaoLoginConfig config = new KakaoLoginConfig();

	@AfterEach
	void clearContext() { SecurityContextHolder.clearContext(); }

	@Test
	void storesInternalUuidInSessionAndRemovesProviderToken() throws Exception {
		UUID userId = UUID.randomUUID();
		when(accounts.signIn("12345", "친구")).thenReturn(new Account(userId, "친구", "USER", true, "mydiary"));
		OAuth2User user = mock(OAuth2User.class);
		when(user.getAttributes()).thenReturn(Map.of("id", 12345L, "kakao_account", Map.of("profile", Map.of("nickname", "친구"))));
		var auth = UsernamePasswordAuthenticationToken.authenticated(user, null, List.of());
		var request = new MockHttpServletRequest();
		var response = new MockHttpServletResponse();
		config.kakaoSuccessHandler(accounts, clients, "http://localhost:5173/login/oauth2/code/kakao").onAuthenticationSuccess(request, response, auth);
		SecurityContext context = (SecurityContext) request.getSession().getAttribute("SPRING_SECURITY_CONTEXT");
		assertThat(context.getAuthentication().getPrincipal()).isEqualTo(userId);
		assertThat(response.getRedirectedUrl()).isEqualTo("http://localhost:5173/?kakao=success");
		verify(clients).removeAuthorizedClient("kakao", auth, request, response);
	}

	@Test
	void clearsAuthenticationWhenIdentityIsMissing() throws Exception {
		OAuth2User user = mock(OAuth2User.class);
		when(user.getAttributes()).thenReturn(Map.of());
		var auth = UsernamePasswordAuthenticationToken.authenticated(user, null, List.of());
		var request = new MockHttpServletRequest();
		request.getSession();
		var response = new MockHttpServletResponse();
		config.kakaoSuccessHandler(accounts, clients, "http://localhost:5173/login/oauth2/code/kakao").onAuthenticationSuccess(request, response, auth);
		assertThat(response.getRedirectedUrl()).isEqualTo("http://localhost:5173/?kakao=error");
		assertThat(request.getSession(false)).isNull();
		assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
	}
}
