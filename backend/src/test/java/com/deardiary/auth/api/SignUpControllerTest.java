package com.deardiary.auth.api;

import com.deardiary.auth.application.SignUpService;
import com.deardiary.auth.domain.SignedUpAccount;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
				  "publicId": "userpublic"
				}
				"""))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.loginId").value("user123"))
			.andExpect(jsonPath("$.phoneNumber").doesNotExist());
	}

	@Test
	void rejectsPublicIdsContainingDigitsPunctuationOrKorean() throws Exception {
		for (String publicId : new String[] { "hello1", "hello.user", "안녕하세요" }) {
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
