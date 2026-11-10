package com.deardiary.auth.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.deardiary.auth.application.SignUpService;
import com.deardiary.auth.domain.SignUpCommand;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
	"PHONE_HMAC_KEY=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
	"PHONE_ENCRYPTION_KEY=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE="
})
class LoginIntegrationTest {
	@Autowired private MockMvc mvc;
	@Autowired private SignUpService signUp;

	@Test
	void loginCreatesSessionAndEnablesCurrentAccount() throws Exception {
		var account = signUp.signUp(new SignUpCommand("logincheck", "password123", "테스트", "01055558888"));
		var csrf = mvc.perform(get("/api/csrf")).andExpect(status().isOk()).andReturn();
		var sessionCookie = csrf.getResponse().getCookie("SESSION");
		String token = JsonPath.read(csrf.getResponse().getContentAsString(), "$.token");
		var login = mvc.perform(post("/api/auth/login").cookie(sessionCookie)
			.header("X-CSRF-TOKEN", token).contentType(MediaType.APPLICATION_JSON)
			.content("{\"loginId\":\"LOGINCHECK\",\"password\":\"password123\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(account.id().toString()))
			.andReturn();
		mvc.perform(get("/api/me").cookie(login.getResponse().getCookie("SESSION")))
			.andExpect(status().isOk()).andExpect(jsonPath("$.id").value(account.id().toString()));
	}

	@Test
	void rejectsMissingCsrfAndInvalidCredentials() throws Exception {
		mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"loginId\":\"missing\",\"password\":\"wrongpass\"}"))
			.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
		var csrf = mvc.perform(get("/api/csrf")).andReturn();
		String token = JsonPath.read(csrf.getResponse().getContentAsString(), "$.token");
		mvc.perform(post("/api/auth/login").cookie(csrf.getResponse().getCookie("SESSION"))
			.header("X-CSRF-TOKEN", token).contentType(MediaType.APPLICATION_JSON)
			.content("{\"loginId\":\"missing\",\"password\":\"wrongpass\"}"))
			.andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		mvc.perform(get("/api/me")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
	}
}
