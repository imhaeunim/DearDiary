package com.deardiary.account.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import com.deardiary.auth.application.SignUpService;
import com.deardiary.auth.domain.SignUpCommand;
import com.deardiary.auth.domain.OAuthAccountEntity;
import com.deardiary.auth.infrastructure.OAuthAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("local")
@TestPropertySource(properties = {
	"PHONE_HMAC_KEY=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
	"PHONE_ENCRYPTION_KEY=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE="
})
class PublicProfileIntegrationTest {
	@Autowired private MockMvc mvc;
	@Autowired private SignUpService signUp;
	@Autowired private OAuthAccountRepository oauthAccounts;
	@Autowired private JdbcClient jdbc;

	private UsernamePasswordAuthenticationToken user(UUID id) {
		return UsernamePasswordAuthenticationToken.authenticated(id, null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
	}

	@Test
	void accountSettingsCanBeViewedAndUpdatedByTheirOwner() throws Exception {
		var account = signUp.signUp(new SignUpCommand("settingstest", "password123", "기존 이름", null));
		mvc.perform(get("/api/me/settings")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/me/settings").with(authentication(user(account.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.loginId").value("settingstest"))
			.andExpect(jsonPath("$.nickname").value("기존 이름")).andExpect(jsonPath("$.acceptsMessages").value(true))
			.andExpect(jsonPath("$.password").doesNotExist()).andExpect(jsonPath("$.passwordHash").doesNotExist());
		mvc.perform(put("/api/me/settings").with(authentication(user(account.id()))).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"nickname\":\"  새 이름  \",\"acceptsMessages\":false}"))
			.andExpect(status().isOk()).andExpect(jsonPath("$.nickname").value("새 이름"))
			.andExpect(jsonPath("$.acceptsMessages").value(false));
		mvc.perform(get("/api/me").with(authentication(user(account.id()))))
			.andExpect(jsonPath("$.nickname").value("새 이름")).andExpect(jsonPath("$.acceptsMessages").value(false));
		mvc.perform(put("/api/me/public-id").with(authentication(user(account.id()))).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"publicId\":\"settingsowner\"}")).andExpect(status().isOk());
		mvc.perform(get("/api/profiles/settingsowner")).andExpect(status().isOk())
			.andExpect(jsonPath("$.nickname").value("새 이름")).andExpect(jsonPath("$.acceptsMessages").value(false));
		var sender = signUp.signUp(new SignUpCommand("settingssender", "password123", "발신자", null));
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "settings-test").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPublicId\":\"settingsowner\",\"body\":\"안녕\",\"anonymous\":true,\"senderName\":\"친구\"}"))
			.andExpect(status().isNotFound());
		mvc.perform(put("/api/me/settings").with(authentication(user(account.id()))).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"nickname\":\"   \",\"acceptsMessages\":true}"))
			.andExpect(status().isBadRequest());
		mvc.perform(put("/api/me/settings").with(authentication(user(account.id())))
			.contentType(MediaType.APPLICATION_JSON).content("{\"nickname\":\"안녕\",\"acceptsMessages\":true}"))
			.andExpect(status().isForbidden());
	}

	@Test
	void changesPasswordOnlyAfterCurrentPasswordIsVerified() throws Exception {
		var account = signUp.signUp(new SignUpCommand("passwordtest", "password123", "계정", null));
		String endpoint = "/api/me/password";
		mvc.perform(put(endpoint).with(authentication(user(account.id()))).with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"currentPassword\":\"wrongpassword\",\"newPassword\":\"newpassword123\"}"))
			.andExpect(status().isBadRequest());
		mvc.perform(put(endpoint).with(authentication(user(account.id()))).with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"currentPassword\":\"password123\",\"newPassword\":\"password123\"}"))
			.andExpect(status().isBadRequest());
		mvc.perform(put(endpoint).with(authentication(user(account.id()))).contentType(MediaType.APPLICATION_JSON)
			.content("{\"currentPassword\":\"password123\",\"newPassword\":\"newpassword123\"}"))
			.andExpect(status().isForbidden());
		mvc.perform(put(endpoint).with(authentication(user(account.id()))).with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"currentPassword\":\"password123\",\"newPassword\":\"newpassword123\"}"))
			.andExpect(status().isNoContent());
		mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"loginId\":\"passwordtest\",\"password\":\"password123\"}"))
			.andExpect(status().isUnauthorized());
		mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"loginId\":\"passwordtest\",\"password\":\"newpassword123\"}"))
			.andExpect(status().isOk());
	}

	@Test
	void shareProfileAndReceiveMessageByPublicId() throws Exception {
		var sender = signUp.signUp(new SignUpCommand("pubsender", "password123", "발신자", "01011110001"));
		var recipient = signUp.signUp(new SignUpCommand("pubreceiver", "password123", "수신자", "01011110002"));
		mvc.perform(put("/api/me/public-id").with(authentication(user(recipient.id()))).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"publicId\":\"HelloUser\"}"))
			.andExpect(status().isOk()).andExpect(jsonPath("$.publicId").value("hellouser"));
		mvc.perform(get("/api/profiles/hellouser"))
			.andExpect(status().isOk()).andExpect(jsonPath("$.nickname").value("수신자"))
			.andExpect(jsonPath("$.id").doesNotExist()).andExpect(jsonPath("$.phoneNumber").doesNotExist());
		mvc.perform(get("/api/me").with(authentication(user(recipient.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.publicId").value("hellouser"));
		String body = "{\"recipientPublicId\":\"@HELLOUSER\",\"body\":\"안녕\",\"anonymous\":true,\"senderName\":\"친구\"}";
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "public-message-1").contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isCreated());
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "public-message-1").contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isOk());
		mvc.perform(get("/api/messages/inbox").with(authentication(user(recipient.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
			.andExpect(jsonPath("$.items[0].senderDisplayName").value("친구"))
			.andExpect(jsonPath("$.items[0].senderId").doesNotExist());
		mvc.perform(put("/api/me/public-id").with(authentication(user(recipient.id()))).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"publicId\":\"anotherid\"}"))
			.andExpect(status().isOk());
		mvc.perform(get("/api/profiles/hellouser")).andExpect(status().isNotFound());
		mvc.perform(get("/api/messages/inbox").with(authentication(user(recipient.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1));
	}

	@Test
	void publicIdsSupportDigitsAndSafePunctuation() throws Exception {
		var account = signUp.signUp(new SignUpCommand("legacyiduser", "password123", "기존 사용자", null));
		jdbc.sql("UPDATE app.users SET public_id = 'legacy.id123' WHERE id = :id").param("id", account.id()).update();
		mvc.perform(get("/api/profiles/legacy.id123"))
			.andExpect(status().isOk()).andExpect(jsonPath("$.nickname").value("기존 사용자"))
			.andExpect(jsonPath("$.acceptsMessages").value(true));
		mvc.perform(put("/api/me/public-id").with(authentication(user(account.id()))).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"publicId\":\"hello_123.test\"}"))
			.andExpect(status().isOk()).andExpect(jsonPath("$.publicId").value("hello_123.test"));
		for (String invalid : List.of("@hello", "hello@user", "안녕하세요")) {
			mvc.perform(put("/api/me/public-id").with(authentication(user(account.id()))).with(csrf())
				.contentType(MediaType.APPLICATION_JSON).content("{\"publicId\":\"" + invalid + "\"}"))
				.andExpect(status().isBadRequest());
		}
		mvc.perform(get("/api/profiles/hello_123.test")).andExpect(status().isOk());
	}

	@Test
	void rejectsDuplicateAndInvalidPublicIds() throws Exception {
		var first = signUp.signUp(new SignUpCommand("idowner1", "password123", "사용자1", "01011110003"));
		var second = signUp.signUp(new SignUpCommand("idowner2", "password123", "사용자2", "01011110004"));
		mvc.perform(put("/api/me/public-id").with(authentication(user(first.id()))).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"publicId\":\"sameid\"}"))
			.andExpect(status().isOk());
		mvc.perform(put("/api/me/public-id").with(authentication(user(second.id()))).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"publicId\":\"bad!\"}"))
			.andExpect(status().isBadRequest());
		mvc.perform(put("/api/me/public-id").with(authentication(user(second.id()))).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content("{\"publicId\":\"SAMEID\"}"))
			.andExpect(status().isConflict());
	}

	@Test
	void storesProviderSpecificIdentitiesSeparately() {
		var user = signUp.signUp(new SignUpCommand("oauthstore", "password123", "소셜", "01011110005"));
		oauthAccounts.saveAndFlush(new OAuthAccountEntity(user.id(), "KAKAO", "12345"));
		oauthAccounts.saveAndFlush(new OAuthAccountEntity(user.id(), "NAVER", "12345"));
		assertThat(oauthAccounts.findByProviderAndProviderUserId("KAKAO", "12345")).get()
			.extracting(OAuthAccountEntity::userId).isEqualTo(user.id());
		assertThat(oauthAccounts.findByProviderAndProviderUserId("NAVER", "12345")).isPresent();
	}
}
