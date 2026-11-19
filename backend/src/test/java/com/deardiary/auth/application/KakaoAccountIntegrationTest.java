package com.deardiary.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.DisabledException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@ActiveProfiles("local")
@TestPropertySource(properties = {
	"PHONE_HMAC_KEY=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
	"PHONE_ENCRYPTION_KEY=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE="
})
class KakaoAccountIntegrationTest {
	@Autowired private KakaoAccountService kakao;
	@Autowired private JdbcClient jdbc;

	@Test
	void createsOneAccountAndReusesItOnLaterLogins() {
		String providerId = Long.toString(Math.floorMod(UUID.randomUUID().getMostSignificantBits(), Long.MAX_VALUE));
		var first = kakao.signIn(providerId, "카카오 친구");
		var again = kakao.signIn(providerId, "바뀐 닉네임");
		assertThat(again.id()).isEqualTo(first.id());
		assertThat(again.nickname()).isEqualTo("카카오 친구");
		assertThat(first.publicId()).matches("^[a-z]{4,30}$");
		assertThat(jdbc.sql("SELECT count(*) FROM app.oauth_accounts WHERE provider='KAKAO' AND provider_user_id=:id")
			.param("id", providerId).query(Integer.class).single()).isEqualTo(1);
		assertThat(jdbc.sql("SELECT count(*) FROM app.password_credentials WHERE user_id=:id")
			.param("id", first.id()).query(Integer.class).single()).isZero();
		var longNickname = kakao.signIn(providerId + "1", "😀".repeat(31));
		assertThat(longNickname.nickname().codePointCount(0, longNickname.nickname().length())).isEqualTo(30);
	}

	@Test
	void rejectsInactiveAccountAndInvalidProviderIdentity() {
		String providerId = Long.toString(Math.floorMod(UUID.randomUUID().getMostSignificantBits(), Long.MAX_VALUE));
		var account = kakao.signIn(providerId, null);
		assertThat(account.nickname()).isEqualTo("카카오 친구");
		jdbc.sql("UPDATE app.users SET status='SUSPENDED', suspended_at=now() WHERE id=:id")
			.param("id", account.id()).update();
		assertThatThrownBy(() -> kakao.signIn(providerId, "다른 이름")).isInstanceOf(DisabledException.class);
		assertThatThrownBy(() -> kakao.signIn("not-a-number", "친구")).isInstanceOf(IllegalArgumentException.class);
	}
}
