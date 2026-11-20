package com.deardiary.auth.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.util.UriComponentsBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@TestPropertySource(properties = {
	"kakao.enabled=true",
	"kakao.client-id=test-kakao-client",
	"kakao.redirect-uri=http://localhost:5173/login/oauth2/code/kakao",
	"PHONE_HMAC_KEY=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
	"PHONE_ENCRYPTION_KEY=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE="
})
class KakaoOAuthIntegrationTest {
	@Autowired private MockMvc mvc;

	@Test
	void startsAuthorizationAndRejectsInvalidStateBeforeTokenExchange() throws Exception {
		mvc.perform(get("/api/auth/providers")).andExpect(status().isOk()).andExpect(jsonPath("$.kakao").value(true));
		var result = mvc.perform(get("/oauth2/authorization/kakao")).andExpect(status().is3xxRedirection())
			.andReturn();
		URI uri = URI.create(result.getResponse().getRedirectedUrl());
		var params = UriComponentsBuilder.fromUri(uri).build().getQueryParams();
		assertThat(uri.getHost()).isEqualTo("kauth.kakao.com");
		assertThat(uri.getPath()).isEqualTo("/oauth/authorize");
		assertThat(params.getFirst("client_id")).isEqualTo("test-kakao-client");
		assertThat(params.getFirst("state")).isNotBlank();
		assertThat(params.getFirst("redirect_uri")).contains("localhost");
		var cookie = result.getResponse().getCookie("SESSION");
		assertThat(cookie).isNotNull();
		mvc.perform(get("/login/oauth2/code/kakao").cookie(cookie).param("code", "fake").param("state", "wrong"))
			.andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("http://localhost:5173/?kakao=error"));
	}
}
