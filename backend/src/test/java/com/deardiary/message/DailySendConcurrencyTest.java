package com.deardiary.message;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import com.deardiary.auth.application.SignUpService;
import com.deardiary.auth.domain.SignUpCommand;
import com.deardiary.message.application.MessageService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
@ActiveProfiles("local")
@TestPropertySource(properties = {
	"PHONE_HMAC_KEY=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
	"PHONE_ENCRYPTION_KEY=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE="
})
class DailySendConcurrencyTest {
	@Autowired private SignUpService signup;
	@Autowired private MessageService messages;
	@Autowired private JdbcClient jdbc;

	@Test
	void simultaneousRequestsCannotExceedThirty() throws Exception {
		String unique = UUID.randomUUID().toString().replace("-", "");
		String phone = "010" + String.format("%08d", Math.floorMod(UUID.randomUUID().getLeastSignificantBits(), 100_000_000L));
		var sender = signup.signUp(new SignUpCommand("c" + unique.substring(0, 20), "password123", "발신", phone));
		String target = phone.equals("01099998888") ? "01099998887" : "01099998888";
		var executor = Executors.newFixedThreadPool(2);
		try {
			for (int i = 0; i < 29; i++) messages.send(sender.id(), target, null, "message", true, "친구", "initial-" + i);
			var start = new CountDownLatch(1);
			var first = executor.submit(() -> sendAfter(start, sender.id(), target, "parallel-a"));
			var second = executor.submit(() -> sendAfter(start, sender.id(), target, "parallel-b"));
			start.countDown();
			assertThat(java.util.List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS)))
				.containsExactlyInAnyOrder(201, 429);
			assertThat(jdbc.sql("SELECT sent_count FROM app.daily_send_counters WHERE sender_id = :id AND counter_date = (now() AT TIME ZONE 'Asia/Seoul')::date")
				.param("id", sender.id()).query(Integer.class).single()).isEqualTo(30);
		} finally {
			executor.shutdownNow();
			jdbc.sql("DELETE FROM app.messages WHERE sender_id = :id").param("id", sender.id()).update();
			jdbc.sql("DELETE FROM app.daily_send_counters WHERE sender_id = :id").param("id", sender.id()).update();
			jdbc.sql("DELETE FROM app.phone_bindings WHERE user_id = :id").param("id", sender.id()).update();
			jdbc.sql("DELETE FROM app.password_credentials WHERE user_id = :id").param("id", sender.id()).update();
			jdbc.sql("DELETE FROM app.users WHERE id = :id").param("id", sender.id()).update();
		}
	}

	private int sendAfter(CountDownLatch start, UUID sender, String phone, String key) throws InterruptedException {
		if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Start timed out");
		try {
			messages.send(sender, phone, null, "message", true, "친구", key);
			return 201;
		} catch (ResponseStatusException exception) {
			return exception.getStatusCode().value();
		}
	}
}
