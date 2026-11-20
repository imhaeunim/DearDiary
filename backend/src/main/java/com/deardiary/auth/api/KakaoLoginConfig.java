package com.deardiary.auth.api;

import com.deardiary.auth.application.KakaoAccountService;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.util.StringUtils;

@Configuration
@ConditionalOnProperty(name = "kakao.enabled", havingValue = "true")
public class KakaoLoginConfig {
	@Bean
	ClientRegistrationRepository clientRegistrationRepository(
		@Value("${kakao.client-id:}") String clientId,
		@Value("${kakao.client-secret:}") String clientSecret,
		@Value("${kakao.redirect-uri:}") String redirectUri) {
		if (!StringUtils.hasText(clientId) || !StringUtils.hasText(redirectUri)) {
			throw new IllegalStateException("Kakao login requires KAKAO_CLIENT_ID and KAKAO_REDIRECT_URI");
		}
		var builder = ClientRegistration.withRegistrationId("kakao")
			.clientId(clientId)
			.clientAuthenticationMethod(StringUtils.hasText(clientSecret)
				? ClientAuthenticationMethod.CLIENT_SECRET_POST : ClientAuthenticationMethod.NONE)
			.authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
			.redirectUri(redirectUri)
			.scope("profile_nickname")
			.authorizationUri("https://kauth.kakao.com/oauth/authorize")
			.tokenUri("https://kauth.kakao.com/oauth/token")
			.userInfoUri("https://kapi.kakao.com/v2/user/me")
			.userNameAttributeName("id")
			.clientName("Kakao");
		if (StringUtils.hasText(clientSecret)) builder.clientSecret(clientSecret);
		return new InMemoryClientRegistrationRepository(builder.build());
	}

	@Bean
	HttpSessionOAuth2AuthorizedClientRepository kakaoAuthorizedClients() {
		return new HttpSessionOAuth2AuthorizedClientRepository();
	}

	@Bean
	AuthenticationSuccessHandler kakaoSuccessHandler(KakaoAccountService accounts,
		HttpSessionOAuth2AuthorizedClientRepository authorizedClients, @Value("${kakao.redirect-uri}") String redirectUri) {
		return (request, response, authentication) -> {
			try {
				OAuth2User user = (OAuth2User) authentication.getPrincipal();
				Object kakaoId = user.getAttributes().get("id");
				if (kakaoId == null) throw new IllegalArgumentException("Missing Kakao user ID");
				String nickname = nickname(user.getAttributes());
				var account = accounts.signIn(kakaoId.toString(), nickname);
				authorizedClients.removeAuthorizedClient("kakao", authentication, request, response);
				Authentication principal = UsernamePasswordAuthenticationToken.authenticated(account.id(), null,
					List.of(new SimpleGrantedAuthority("ROLE_" + account.role())));
				var context = SecurityContextHolder.createEmptyContext();
				context.setAuthentication(principal);
				SecurityContextHolder.setContext(context);
				new HttpSessionSecurityContextRepository().saveContext(context, request, response);
				response.sendRedirect(frontendRedirect(redirectUri, "success"));
			} catch (RuntimeException exception) {
				authorizedClients.removeAuthorizedClient("kakao", authentication, request, response);
				SecurityContextHolder.clearContext();
				if (request.getSession(false) != null) request.getSession(false).invalidate();
				response.sendRedirect(frontendRedirect(redirectUri, "error"));
			}
		};
	}

	@Bean
	AuthenticationFailureHandler kakaoFailureHandler(@Value("${kakao.redirect-uri}") String redirectUri) {
		return (request, response, exception) -> response.sendRedirect(frontendRedirect(redirectUri, "error"));
	}

	private static String frontendRedirect(String redirectUri, String status) {
		URI uri = URI.create(redirectUri);
		if (uri.getHost() == null || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme())))
			throw new IllegalArgumentException("Kakao redirect URI must be an absolute HTTP URL");
		return uri.getScheme() + "://" + uri.getRawAuthority() + "/?kakao=" + status;
	}

	private static String nickname(Map<String, Object> attributes) {
		Object account = attributes.get("kakao_account");
		if (account instanceof Map<?, ?> data && data.get("profile") instanceof Map<?, ?> profile
			&& profile.get("nickname") instanceof String nickname) return nickname;
		return null;
	}
}
