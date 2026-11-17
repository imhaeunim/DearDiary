package com.deardiary.message;

import static org.assertj.core.api.Assertions.assertThat;

import com.deardiary.auth.application.SignUpService;
import com.deardiary.auth.domain.SignUpCommand;
import com.deardiary.message.application.MessageService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest
@Transactional
@ActiveProfiles("production")
@TestPropertySource(properties = {
	"PHONE_HMAC_KEY=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
	"PHONE_ENCRYPTION_KEY=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE="
})
class MessageProductionPolicyTest {
	@Autowired private SignUpService signUp;
	@Autowired private MessageService messages;
	@Autowired private JdbcClient jdbc;

	@Test
	void doesNotDeliverPendingMessageOnUnverifiedSignup() {
		var sender = signUp.signUp(new SignUpCommand("prodfrom", "password123", "발신", "01050505050"));
		var sent = messages.send(sender.id(), "01060606060", null, "hello", true, "친구", "prod-test");
		assertThat(sent.message().recipientId()).isNull();
		var recipient = signUp.signUp(new SignUpCommand("prodto", "password123", "수신", "01060606060"));
		assertThat(messages.inbox(recipient.id(), null, null, 20)).isEmpty();
		Integer pending = jdbc.sql("SELECT count(*) FROM app.messages WHERE id = :id AND recipient_id IS NULL AND pending_phone_hmac IS NOT NULL")
			.param("id", sent.message().id()).query(Integer.class).single();
		assertThat(pending).isEqualTo(1);
	}

	@Test
	void keepsMessagesPendingForExistingUnverifiedRecipientInProduction() {
		var sender = signUp.signUp(new SignUpCommand("existfrom", "password123", "발신", "01070707070"));
		var recipient = signUp.signUp(new SignUpCommand("existto", "password123", "수신", "01080808080"));
		var sent = messages.send(sender.id(), "01080808080", "hello", false, "existing-test");
		assertThat(sent.message().recipientId()).isNull();
		assertThat(messages.inbox(recipient.id(), null, null, 20)).isEmpty();
	}
}
