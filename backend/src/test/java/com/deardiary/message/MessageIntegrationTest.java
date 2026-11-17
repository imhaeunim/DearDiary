package com.deardiary.message;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
	void inboxPaginatesGuestAndMemberDiariesTogether() throws Exception {
		jdbc.sql("ALTER TABLE app.messages ALTER COLUMN sender_id DROP NOT NULL").update();
		var receiver = signUp.signUp(new SignUpCommand("inboxpagesowner", "password123", "받는이", null));
		var sender = signUp.signUp(new SignUpCommand("inboxpagessender", "password123", "보낸이", null));
		jdbc.sql("UPDATE app.users SET public_id = 'inbox.pages' WHERE id = :id").param("id", receiver.id()).update();
		for (int i = 0; i < 27; i++) messages.sendAsGuest("inbox.pages", "비회원 일기 " + i, "친구", "guest-page-" + i);
		for (int i = 0; i < 13; i++) messages.send(sender.id(), null, "inbox.pages", "회원 일기 " + i, false, "member-page-" + i);
		String first = mvc.perform(get("/api/messages/inbox").with(authentication(user(receiver.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(20))
			.andExpect(jsonPath("$.nextCursor").isNotEmpty()).andReturn().getResponse().getContentAsString();
		String cursor = com.jayway.jsonpath.JsonPath.read(first, "$.nextCursor");
		mvc.perform(get("/api/messages/inbox").param("cursor", cursor).with(authentication(user(receiver.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(20))
			.andExpect(jsonPath("$.nextCursor").doesNotExist());
	}

	@Test
	void guestCanSendWithRequiredNameToMemberProfile() throws Exception {
		jdbc.sql("ALTER TABLE app.messages ALTER COLUMN sender_id DROP NOT NULL").update();
		var receiver = signUp.signUp(new SignUpCommand("guestreceiver", "password123", "수신", null));
		jdbc.sql("UPDATE app.users SET public_id = 'guest.receiver' WHERE id = :id").param("id", receiver.id()).update();
		mvc.perform(post("/api/messages/public")
			.header("Idempotency-Key", "guest-diary").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPublicId\":\"guest.receiver\",\"body\":\"2026년에도 행복해\",\"senderName\":\"지나가던 친구\",\"anonymous\":true}"))
			.andExpect(status().isCreated());
		mvc.perform(get("/api/messages/inbox").with(authentication(user(receiver.id()))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].senderDisplayName").value("지나가던 친구"))
			.andExpect(jsonPath("$.items[0].anonymous").value(true));
		mvc.perform(post("/api/messages/public")
			.header("Idempotency-Key", "guest-no-name").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPublicId\":\"guest.receiver\",\"body\":\"안녕\",\"senderName\":\" \",\"anonymous\":true}"))
			.andExpect(status().isBadRequest());
	}

	@Test
	void signupWithoutPhoneAndSendOnlyToPublicId() throws Exception {
		String response = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
			.content("{\"loginId\":\"idonlysender\",\"password\":\"password123\",\"nickname\":\"발신\",\"publicId\":\"idonly.sender\"}"))
			.andExpect(status().isCreated()).andExpect(jsonPath("$.phoneNumber").doesNotExist())
			.andReturn().getResponse().getContentAsString();
		UUID sender = UUID.fromString(com.jayway.jsonpath.JsonPath.read(response, "$.id"));
		var receiver = signUp.signUp(new SignUpCommand("idonlyreceiver", "password123", "수신", null));
		jdbc.sql("UPDATE app.users SET public_id = 'id.receiver' WHERE id = :id").param("id", receiver.id()).update();
		mvc.perform(post("/api/messages").with(authentication(user(sender))).with(csrf())
			.header("Idempotency-Key", "id-only").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPublicId\":\"id.receiver\",\"body\":\"안녕\",\"anonymous\":true,\"senderName\":\"친구\"}"))
			.andExpect(status().isCreated());
		mvc.perform(get("/api/messages/inbox").with(authentication(user(receiver.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.items[0].senderDisplayName").value("친구"));
		mvc.perform(post("/api/messages").with(authentication(user(sender))).with(csrf())
			.header("Idempotency-Key", "phone-disabled").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPhone\":\"01012345678\",\"body\":\"안녕\",\"anonymous\":true,\"senderName\":\"친구\"}"))
			.andExpect(status().isBadRequest());
		mvc.perform(post("/api/messages").with(authentication(user(sender))).with(csrf())
			.header("Idempotency-Key", "both-disabled").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPhone\":\"01012345678\",\"recipientPublicId\":\"id.receiver\",\"body\":\"안녕\",\"anonymous\":true,\"senderName\":\"친구\"}"))
			.andExpect(status().isBadRequest());
	}

	@Test
	void blocksAnonymousOnlyOrAllWithoutExposingTheSender() throws Exception {
		var sender = signUp.signUp(new SignUpCommand("blocksender", "password123", "발신", "01041112221"));
		var receiver = signUp.signUp(new SignUpCommand("blockreceiver", "password123", "수신", "01041112222"));
		jdbc.sql("UPDATE app.users SET public_id = 'block.receiver' WHERE id = :id").param("id", receiver.id()).update();
		var stranger = signUp.signUp(new SignUpCommand("blockstranger", "password123", "타인", "01041112223"));
		var original = messages.send(sender.id(), "01041112222", null, "최초", true, "친구", "block-original").message().id();
		String path = "/api/messages/" + original + "/block";
		mvc.perform(put(path).with(authentication(user(stranger.id()))).with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"mode\":\"ALL\"}")).andExpect(status().isNotFound());
		String response = mvc.perform(put(path).with(authentication(user(receiver.id()))).with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"mode\":\"ANONYMOUS\"}")).andExpect(status().isOk())
			.andExpect(jsonPath("$.mode").value("ANONYMOUS")).andExpect(jsonPath("$.userId").doesNotExist())
			.andReturn().getResponse().getContentAsString();
		String blockId = com.jayway.jsonpath.JsonPath.read(response, "$.blockId");
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "blocked-anon").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPublicId\":\"block.receiver\",\"body\":\"hello\",\"anonymous\":true,\"senderName\":\"친구\"}"))
			.andExpect(status().isNotFound());
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "allowed-name").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPublicId\":\"block.receiver\",\"body\":\"hello\",\"anonymous\":false}"))
			.andExpect(status().isCreated());
		mvc.perform(put(path).with(authentication(user(receiver.id()))).with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"mode\":\"ALL\"}")).andExpect(status().isOk());
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "blocked-name").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPublicId\":\"block.receiver\",\"body\":\"hello\",\"anonymous\":false}"))
			.andExpect(status().isNotFound());
		mvc.perform(put(path).with(authentication(user(receiver.id()))).with(csrf()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"mode\":\"ANONYMOUS\"}")).andExpect(status().isConflict());
		mvc.perform(get("/api/blocks").with(authentication(user(receiver.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$[0].blockId").value(blockId))
			.andExpect(jsonPath("$[0].userId").doesNotExist());
		mvc.perform(delete("/api/blocks/" + blockId).with(authentication(user(stranger.id()))).with(csrf()))
			.andExpect(status().isNotFound());
		mvc.perform(delete("/api/blocks/" + blockId).with(authentication(user(receiver.id()))).with(csrf()))
			.andExpect(status().isNoContent());
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "unblocked-anon").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPublicId\":\"block.receiver\",\"body\":\"hello\",\"anonymous\":true,\"senderName\":\"친구\"}"))
			.andExpect(status().isCreated());
	}

	@Test
	void dailyLimitCountsMessagesButNotFailuresOrRetries() throws Exception {
		var sender = signUp.signUp(new SignUpCommand("limitsender", "password123", "발신", "01051112221"));
		var receiver = signUp.signUp(new SignUpCommand("limitreceiver", "password123", "수신", "01051112222"));
		jdbc.sql("UPDATE app.users SET public_id = 'limit.receiver' WHERE id = :id").param("id", receiver.id()).update();
		jdbc.sql("UPDATE app.users SET public_id = 'limit.sender' WHERE id = :id").param("id", sender.id()).update();

		for (int i = 0; i < 29; i++) messages.send(sender.id(), null, "limit.receiver", "대기", true, "친구", "limit-" + i);
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "limit-0").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPublicId\":\"limit.receiver\",\"body\":\"대기\",\"anonymous\":true,\"senderName\":\"친구\"}"))
			.andExpect(status().isOk());
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "limit-self").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPublicId\":\"limit.sender\",\"body\":\"self\",\"anonymous\":false}"))
			.andExpect(status().isBadRequest());
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "limit-last").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPublicId\":\"limit.receiver\",\"body\":\"last\",\"anonymous\":true,\"senderName\":\"친구\"}")).andExpect(status().isCreated());
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "limit-over").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPublicId\":\"limit.receiver\",\"body\":\"over\",\"anonymous\":true,\"senderName\":\"친구\"}"))
			.andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"));
		Integer count = jdbc.sql("SELECT sent_count FROM app.daily_send_counters WHERE sender_id = :id AND counter_date = (now() AT TIME ZONE 'Asia/Seoul')::date")
			.param("id", sender.id()).query(Integer.class).single();
		assertThat(count).isEqualTo(30);
	}

	@Test
	void priorKoreanCalendarDayDoesNotUseTodaysLimit() {
		var sender = signUp.signUp(new SignUpCommand("limitreset", "password123", "발신", "01061112221"));
		jdbc.sql("INSERT INTO app.daily_send_counters (sender_id, counter_date, sent_count) VALUES (:id, (now() AT TIME ZONE 'Asia/Seoul')::date - 1, 30)")
			.param("id", sender.id()).update();
		messages.send(sender.id(), "01061112222", "새로운 날", false, "new-day");
		Integer count = jdbc.sql("SELECT sent_count FROM app.daily_send_counters WHERE sender_id = :id AND counter_date = (now() AT TIME ZONE 'Asia/Seoul')::date")
			.param("id", sender.id()).query(Integer.class).single();
		assertThat(count).isEqualTo(1);
	}

	@Test
	void deletingMessagesOnlyHidesThemFromTheDeletingUser() throws Exception {
		var sender = signUp.signUp(new SignUpCommand("deletefrom", "password123", "발신", "01021112221"));
		var receiver = signUp.signUp(new SignUpCommand("deleteto", "password123", "수신", "01021112222"));
		var other = signUp.signUp(new SignUpCommand("deleteother", "password123", "타인", "01021112223"));
		var first = messages.send(sender.id(), "01021112222", null, "보낸 사람 삭제", true, "친구", "delete-first").message().id();
		var second = messages.send(sender.id(), "01021112222", "받는 사람 삭제", false, "delete-second").message().id();
		mvc.perform(get("/api/messages/sent").with(authentication(user(sender.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(2))
			.andExpect(jsonPath("$.items[0].body").value("받는 사람 삭제"))
			.andExpect(jsonPath("$.items[0].recipientId").doesNotExist());
		mvc.perform(delete("/api/messages/" + first).with(authentication(user(other.id()))).with(csrf()))
			.andExpect(status().isNotFound());
		mvc.perform(delete("/api/messages/" + first).with(authentication(user(sender.id()))))
			.andExpect(status().isForbidden());
		mvc.perform(delete("/api/messages/" + first).with(authentication(user(sender.id()))).with(csrf()))
			.andExpect(status().isNoContent());
		mvc.perform(delete("/api/messages/" + first).with(authentication(user(sender.id()))).with(csrf()))
			.andExpect(status().isNoContent());
		mvc.perform(get("/api/messages/sent").with(authentication(user(sender.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
			.andExpect(jsonPath("$.items[0].id").value(second.toString()));
		mvc.perform(get("/api/messages/" + first).with(authentication(user(receiver.id())))).andExpect(status().isOk());
		mvc.perform(delete("/api/messages/" + second).with(authentication(user(receiver.id()))).with(csrf()))
			.andExpect(status().isNoContent());
		mvc.perform(get("/api/messages/" + second).with(authentication(user(receiver.id())))).andExpect(status().isNotFound());
		mvc.perform(get("/api/messages/sent").with(authentication(user(sender.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(second.toString()));

	}

	@Test
	void deletedPendingMessageIsStillDeliveredAndSentListUsesCursors() throws Exception {
		var sender = signUp.signUp(new SignUpCommand("pendingfrom", "password123", "발신", "01031112221"));
		var pending = messages.send(sender.id(), "01031112222", null, "대기 중", true, "친구", "pending-delete").message().id();
		mvc.perform(delete("/api/messages/" + pending).with(authentication(user(sender.id()))).with(csrf()))
			.andExpect(status().isNoContent());
		var receiver = signUp.signUp(new SignUpCommand("pendingto", "password123", "수신", "01031112222"));
		mvc.perform(get("/api/messages/" + pending).with(authentication(user(receiver.id())))).andExpect(status().isOk());
		for (int i = 0; i < 21; i++) messages.send(sender.id(), "01031112222", "page " + i, false, "page-" + i);
		String firstPage = mvc.perform(get("/api/messages/sent").with(authentication(user(sender.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(20))
			.andReturn().getResponse().getContentAsString();
		String cursor = com.jayway.jsonpath.JsonPath.read(firstPage, "$.nextCursor");
		mvc.perform(get("/api/messages/sent").param("cursor", cursor).with(authentication(user(sender.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
			.andExpect(jsonPath("$.nextCursor").doesNotExist());
		mvc.perform(get("/api/messages/sent").param("cursor", "bad").with(authentication(user(sender.id()))))
			.andExpect(status().isBadRequest());
		mvc.perform(get("/api/messages/sent")).andExpect(status().isUnauthorized());
	}

	@Test
	void anonymousPublicIdMessageCanBeReadWithoutRevealingSender() throws Exception {
		var sender = signUp.signUp(new SignUpCommand("aliasfrom", "password123", "원래닉네임", "01011112221"));
		var recipient = signUp.signUp(new SignUpCommand("aliasto", "password123", "받는사람", "01011112222"));
		var stranger = signUp.signUp(new SignUpCommand("aliasother", "password123", "다른사람", "01011112223"));
		jdbc.sql("UPDATE app.users SET public_id = 'alias.receiver' WHERE id = :id").param("id", recipient.id()).update();
		String sent = mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "alias-send").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPublicId\":\"alias.receiver\",\"body\":\"안녕\",\"anonymous\":true,\"senderName\":\"비밀 친구\"}"))
			.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		String id = com.jayway.jsonpath.JsonPath.read(sent, "$.id");
		mvc.perform(get("/api/messages/inbox").with(authentication(user(recipient.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.items[0].senderDisplayName").value("비밀 친구"))
			.andExpect(jsonPath("$.items[0].senderId").doesNotExist());
		mvc.perform(get("/api/messages/" + id).with(authentication(user(recipient.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.senderDisplayName").value("비밀 친구"))
			.andExpect(jsonPath("$.senderId").doesNotExist()).andExpect(jsonPath("$.publicId").doesNotExist());
		mvc.perform(get("/api/messages/" + id).with(authentication(user(stranger.id()))))
			.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
		mvc.perform(patch("/api/messages/" + id + "/read").with(authentication(user(stranger.id()))).with(csrf()))
			.andExpect(status().isNotFound());
		String firstRead = mvc.perform(patch("/api/messages/" + id + "/read").with(authentication(user(recipient.id()))).with(csrf()))
			.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		String secondRead = mvc.perform(patch("/api/messages/" + id + "/read").with(authentication(user(recipient.id()))).with(csrf()))
			.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		assertThat((String) com.jayway.jsonpath.JsonPath.read(firstRead, "$.readAt"))
			.isNotNull().isEqualTo((String) com.jayway.jsonpath.JsonPath.read(secondRead, "$.readAt"));
		mvc.perform(get("/api/messages/inbox").with(authentication(user(recipient.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.items[0].readAt").isNotEmpty());

	}

	@Test
	void sendsAnonymousAndNamedMessagesAndPreventsDuplicateRequests() throws Exception {
		var sender = signUp.signUp(new SignUpCommand("msgsender", "password123", "보낸사람", "01010101010"));
		var recipient = signUp.signUp(new SignUpCommand("msgrecipient", "password123", "받는사람", "01020202020"));
		jdbc.sql("UPDATE app.users SET public_id = 'message.recipient' WHERE id = :id").param("id", recipient.id()).update();
		String anonymous = "{\"recipientPublicId\":\"message.recipient\",\"body\":\"안녕\",\"anonymous\":true,\"senderName\":\"친구\"}";
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "request-anon").contentType(MediaType.APPLICATION_JSON).content(anonymous))
			.andExpect(status().isCreated()).andExpect(jsonPath("$.anonymous").value(true));
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "request-anon").contentType(MediaType.APPLICATION_JSON).content(anonymous))
			.andExpect(status().isOk());
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "request-anon").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPublicId\":\"message.recipient\",\"body\":\"다른 내용\",\"anonymous\":true,\"senderName\":\"친구\"}"))
			.andExpect(status().isConflict());
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "request-named").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPublicId\":\"message.recipient\",\"body\":\"반가워\",\"anonymous\":false}"))
			.andExpect(status().isCreated());
		jdbc.sql("UPDATE app.users SET nickname = :nickname WHERE id = :id")
			.param("nickname", "변경된닉네임").param("id", sender.id()).update();
		mvc.perform(get("/api/messages/inbox").with(authentication(user(recipient.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(2))
			.andExpect(jsonPath("$.items[0].senderDisplayName").value("변경된닉네임"))
			.andExpect(jsonPath("$.items[1].senderDisplayName").value("친구"))
			.andExpect(jsonPath("$.items[1].senderId").doesNotExist());
		mvc.perform(get("/api/messages/inbox").with(authentication(user(sender.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(0));
	}

	@Test
	void senderDiaryLinkIsOnlyAvailableForNamedMessagesFromActivePublicProfiles() throws Exception {
		var sender = signUp.signUp(new SignUpCommand("diarylinksender", "password123", "보낸사람", null));
		var recipient = signUp.signUp(new SignUpCommand("diarylinkreceiver", "password123", "받는사람", null));
		var stranger = signUp.signUp(new SignUpCommand("diarylinkstranger", "password123", "다른사람", null));
		jdbc.sql("UPDATE app.users SET public_id = 'diary.link.sender' WHERE id = :id").param("id", sender.id()).update();
		jdbc.sql("UPDATE app.users SET public_id = 'diary.link.receiver' WHERE id = :id").param("id", recipient.id()).update();
		var named = messages.send(sender.id(), null, "diary.link.receiver", "반가워", false, "diary-link-named").message().id();
		var anonymous = messages.send(sender.id(), null, "diary.link.receiver", "안녕", true, "친구", "diary-link-anonymous").message().id();

		mvc.perform(get("/api/messages/" + named).with(authentication(user(recipient.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.senderPublicId").value("diary.link.sender"));
		mvc.perform(patch("/api/messages/" + named + "/read").with(authentication(user(recipient.id()))).with(csrf()))
			.andExpect(status().isOk()).andExpect(jsonPath("$.senderPublicId").value("diary.link.sender"));
		mvc.perform(get("/api/messages/" + anonymous).with(authentication(user(recipient.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.senderPublicId").doesNotExist());
		mvc.perform(get("/api/messages/" + named).with(authentication(user(stranger.id()))))
			.andExpect(status().isNotFound());
		jdbc.sql("UPDATE app.users SET public_id = null WHERE id = :id").param("id", sender.id()).update();
		mvc.perform(get("/api/messages/" + named).with(authentication(user(recipient.id()))))
			.andExpect(status().isOk()).andExpect(jsonPath("$.senderPublicId").doesNotExist());
	}

	@Test
	void requiresAuthenticationAndCsrf() throws Exception {
		mvc.perform(get("/api/messages/inbox")).andExpect(status().isUnauthorized());
		mvc.perform(post("/api/messages").with(authentication(user(UUID.randomUUID())))
			.header("Idempotency-Key", "test-key").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPublicId\":\"message.recipient\",\"body\":\"안녕\",\"anonymous\":true,\"senderName\":\"친구\"}"))
			.andExpect(status().isForbidden());
	}

	@Test
	void rejectsSelfSendMissingKeyAndBlockedRecipient() throws Exception {
		var sender = signUp.signUp(new SignUpCommand("safetyfrom", "password123", "발신", "01030303030"));
		var recipient = signUp.signUp(new SignUpCommand("safetyto", "password123", "수신", "01040404040"));
		jdbc.sql("UPDATE app.users SET public_id = 'safety.sender' WHERE id = :id").param("id", sender.id()).update();
		jdbc.sql("UPDATE app.users SET public_id = 'safety.recipient' WHERE id = :id").param("id", recipient.id()).update();
		String self = "{\"recipientPublicId\":\"safety.sender\",\"body\":\"hello\",\"anonymous\":false}";
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "self").contentType(MediaType.APPLICATION_JSON).content(self))
			.andExpect(status().isBadRequest());
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.contentType(MediaType.APPLICATION_JSON).content(self)).andExpect(status().isBadRequest());
		jdbc.sql("INSERT INTO app.blocks (blocker_id, blocked_id) VALUES (:recipient, :sender)")
			.param("recipient", recipient.id()).param("sender", sender.id()).update();
		mvc.perform(post("/api/messages").with(authentication(user(sender.id()))).with(csrf())
			.header("Idempotency-Key", "blocked").contentType(MediaType.APPLICATION_JSON)
			.content("{\"recipientPublicId\":\"safety.recipient\",\"body\":\"hello\",\"anonymous\":false}"))
			.andExpect(status().isNotFound());
	}

	@Test
	void localSignupReceivesPendingMessagesWithoutTransferringClaimedMessages() {
		var sender = signUp.signUp(new SignUpCommand("localfrom", "password123", "발신", "01050505050"));
		var sent = messages.send(sender.id(), "01060606060", null, "hello", true, "친구", "local-test");
		assertThat(sent.message().recipientId()).isNull();
		var recipient = signUp.signUp(new SignUpCommand("localto", "password123", "수신", "01060606060"));
		var received = messages.inbox(recipient.id(), null, null, 20);
		assertThat(received).hasSize(1);
		assertThat(received.getFirst().senderDisplayName()).isEqualTo("친구");
		jdbc.sql("UPDATE app.phone_bindings SET revoked_at = clock_timestamp() WHERE user_id = :id")
			.param("id", recipient.id()).update();
		var newOwner = signUp.signUp(new SignUpCommand("localnew", "password123", "다른사용자", "01060606060"));
		assertThat(messages.inbox(newOwner.id(), null, null, 20)).isEmpty();
		assertThat(messages.inbox(recipient.id(), null, null, 20)).hasSize(1);
	}
}
