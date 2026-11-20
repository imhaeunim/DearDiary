package com.deardiary.auth.api;

import com.deardiary.auth.application.SignUpService;
import com.deardiary.auth.domain.SignedUpAccount;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class SignUpControllerTest {

	private final SignUpService service = mock(SignUpService.class);
	private final MockMvc mockMvc = MockMvcBuilders
		.standaloneSetup(new SignUpController(service))
		.build();

	@Test
	void checksBothIdTypes() throws Exception {
		when(service.loginIdAvailable("user123")).thenReturn(false);
		when(service.publicIdAvailable("user_123")).thenReturn(true);
		mockMvc.perform(get("/api/auth/signup/availability").param("type", "loginId").param("value", "user123"))
			.andExpect(status().isOk()).andExpect(jsonPath("$.available").value(false));
		mockMvc.perform(get("/api/auth/signup/availability").param("type", "publicId").param("value", "user_123"))
			.andExpect(status().isOk()).andExpect(jsonPath("$.available").value(true));
	}

	@Test
	void signsUpWithLoginIdPasswordAndNickname() throws Exception {
		when(service.signUp(any())).thenReturn(new SignedUpAccount(
			UUID.fromString("20000000-0000-0000-0000-000000000001"),
			"user123",
			"민준",
			"+821012345678",
			"USER"
		));

		mockMvc.perform(post("/api/auth/signup")
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
				{
				  "loginId": "user123",
				  "password": "password123",
				  "nickname": "민준",
				  "publicId": "user_123.test"
				}
				"""))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.loginId").value("user123"))
			.andExpect(jsonPath("$.phoneNumber").doesNotExist());
	}

	@Test
	void rejectsInvalidPublicIds() throws Exception {
		for (String publicId : new String[] { "@hello", "hello@user", "안녕하세요" }) {
			mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
				.content("{\"loginId\":\"user123\",\"password\":\"password123\",\"nickname\":\"민준\",\"publicId\":\"" + publicId + "\"}"))
				.andExpect(status().isBadRequest());
		}
	}

	@Test
	void rejectsMissingPublicId() throws Exception {
		mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
			.content("{\"loginId\":\"user123\",\"password\":\"password123\",\"nickname\":\"민준\"}"))
			.andExpect(status().isBadRequest());
	}

	@Test
	void rejectsAnInvalidLoginId() throws Exception {
		mockMvc.perform(post("/api/auth/signup")
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
				{
				  "loginId": "a",
				  "password": "password123",
				  "nickname": "민준",
				  "publicId": "userpublic"
				}
				"""))
			.andExpect(status().isBadRequest());
	}

	@Test
	void rejectsPhoneUntilPhoneSignupIsSupported() throws Exception {
		mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
			.content("{\"loginId\":\"user123\",\"password\":\"password123\",\"nickname\":\"민준\",\"publicId\":\"userpublic\",\"phoneNumber\":\"01012345678\"}"))
			.andExpect(status().isBadRequest());
	}
}
