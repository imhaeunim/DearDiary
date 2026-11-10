package com.deardiary.message;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import com.deardiary.auth.application.SignUpService;
import com.deardiary.auth.domain.SignUpCommand;
import com.deardiary.message.application.MessageService;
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
class MessageIntegrationTest {
	@Autowired private MockMvc mvc;
	@Autowired private SignUpService signUp;
	@Autowired private JdbcClient jdbc;
	@Autowired private MessageService messages;

	private UsernamePasswordAuthenticationToken user(UUID id) {
		return UsernamePasswordAuthenticationToken.authenticated(id, null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
	}

	@Test
	void sendsAnonymousAndNamedMessagesAndPreventsDuplicateRequests() throws Exception {
		var sender = signUp.signUp(new SignUpCommand("msgsender", "password123", "보낸사람", "01010101010"));
		var recipient = signUp.signUp(new SignUpCommand("msgrecipient", "password123", "받는사람", "01020202020"));
		String anonymous = "{\"recipientPhone\":\"010-2020-2020\",\"body\":\"안녕\",\"anonymous\":true}";
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "request-anon").contentType(MediaType.APPLICATION_JSON).content(anonymous))
			.andExpect(status().isCreated()).andExpect(jsonPath("$.anonymous").value(true));
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "request-anon").contentType(MediaType.APPLICATION_JSON).content(anonymous))
			.andExpect(status().isOk());
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "request-anon").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPhone\":\"01020202020\",\"body\":\"다른 내용\",\"anonymous\":true}"))
			.andExpect(status().isConflict());
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "request-named").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPhone\":\"01020202020\",\"body\":\"반가워\",\"anonymous\":false}"))
			.andExpect(status().isCreated());
		jdbc.sql("UPDATE app.users SET nickname = :nickname WHERE id = :id")
			.param("nickname", "변경된닉네임").param("id", sender.id()).update();
		mvc.perform(get("/api/messages/inbox").with(authentication(user(recipient.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(2))
			.andExpect(jsonPath("$.items[0].senderDisplayName").value("변경된닉네임"))
			.andExpect(jsonPath("$.items[1].senderDisplayName").value("익명"))
			.andExpect(jsonPath("$.items[1].senderId").doesNotExist());
		mvc.perform(get("/api/messages/inbox").with(authentication(user(sender.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(0));
	}

	@Test
	void requiresAuthenticationAndCsrf() throws Exception {
		mvc.perform(get("/api/messages/inbox")).andExpect(status().isUnauthorized());
		mvc.perform(post("/api/messages").with(authentication(user(UUID.randomUUID())))
			.header("Idempotency-Key", "test-key").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPhone\":\"01020202020\",\"body\":\"안녕\",\"anonymous\":true}"))
			.andExpect(status().isForbidden());
	}

	@Test
	void rejectsSelfSendMissingKeyAndBlockedRecipient() throws Exception {
		var sender = signUp.signUp(new SignUpCommand("safetyfrom", "password123", "발신", "01030303030"));
		var recipient = signUp.signUp(new SignUpCommand("safetyto", "password123", "수신", "01040404040"));
		String self = "{\"recipientPhone\":\"01030303030\",\"body\":\"hello\",\"anonymous\":false}";
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "self").contentType(MediaType.APPLICATION_JSON).content(self))
			.andExpect(status().isBadRequest());
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content(self)).andExpect(status().isBadRequest());
		jdbc.sql("INSERT INTO app.blocks (blocker_id, blocked_id) VALUES (:recipient, :sender)")
			.param("recipient", recipient.id()).param("sender", sender.id()).update();
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "blocked").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPhone\":\"01040404040\",\"body\":\"hello\",\"anonymous\":false}"))
			.andExpect(status().isNotFound());
	}

	@Test
	void localSignupReceivesPendingMessagesWithoutTransferringClaimedMessages() {
		var sender = signUp.signUp(new SignUpCommand("localfrom", "password123", "발신", "01050505050"));
		var sent = messages.send(sender.id(), "01060606060", "hello", true, "local-test");
		assertThat(sent.message().recipientId()).isNull();
		var recipient = signUp.signUp(new SignUpCommand("localto", "password123", "수신", "01060606060"));
		var received = messages.inbox(recipient.id(), null, null, 20);
		assertThat(received).hasSize(1);
		assertThat(received.getFirst().senderDisplayName()).isEqualTo("익명");
		jdbc.sql("UPDATE app.phone_bindings SET revoked_at = clock_timestamp() WHERE user_id = :id")
			.param("id", recipient.id()).update();
		var newOwner = signUp.signUp(new SignUpCommand("localnew", "password123", "다른사용자", "01060606060"));
		assertThat(messages.inbox(newOwner.id(), null, null, 20)).isEmpty();
		assertThat(messages.inbox(recipient.id(), null, null, 20)).hasSize(1);
	}
}
