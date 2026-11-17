package com.deardiary.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import com.deardiary.auth.domain.SignUpCommand;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@TestPropertySource(properties = {
	"PHONE_HMAC_KEY=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
	"PHONE_ENCRYPTION_KEY=AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE="
})
class SignUpPersistenceTest {
	@Autowired
	private SignUpService signUpService;
	@Autowired
	private JdbcClient jdbc;

	@Test
	void rejectsDuplicatePublicIdsIgnoringCase() {
		String publicId = "p" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
		signUpService.signUp(new SignUpCommand("first" + publicId, "password123", "첫 사용자", null, publicId));
		assertThatThrownBy(() -> signUpService.signUp(new SignUpCommand("other" + publicId, "password123", "두 번째", null, publicId.toUpperCase())))
			.isInstanceOf(SignUpConflictException.class);
	}

	@Test
	void savesChosenPublicIdAndSuggestsUnusedId() {
		String publicId = "p" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
		var account = signUpService.signUp(new SignUpCommand("login" + publicId, "password123", "테스트", null, publicId.toUpperCase()));
		String saved = jdbc.sql("SELECT public_id FROM app.users WHERE id = :id")
			.param("id", account.id()).query(String.class).single();
		assertThat(saved).isEqualTo(publicId);
		String suggested = signUpService.suggestPublicId();
		assertThat(suggested).matches("^[a-z0-9][a-z0-9._-]{3,29}$");
		assertThat(jdbc.sql("SELECT count(*) FROM app.users WHERE public_id = :id")
			.param("id", suggested).query(Integer.class).single()).isZero();
	}

	@Test
	void signsUpWithoutPhoneBinding() {
		String loginId = "no" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
		var account = signUpService.signUp(new SignUpCommand(loginId, "password123", "테스트", null));
		Integer count = jdbc.sql("SELECT count(*) FROM app.phone_bindings WHERE user_id = :id")
			.param("id", account.id()).query(Integer.class).single();
		assertThat(count).isZero();
	}

	@Test
	void persistsTheThreeAccountRecordsInOneTransaction() {
		String loginId = "test" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
		var account = signUpService.signUp(new SignUpCommand(loginId, "password123", "테스트", "01055559999"));
		Integer count = jdbc.sql("""
			SELECT count(*) FROM app.users u
			JOIN app.password_credentials c ON c.user_id = u.id
			JOIN app.phone_bindings p ON p.user_id = u.id
			WHERE u.id = :id AND c.login_id = :loginId AND p.verification_source = 'UNVERIFIED'
			""").param("id", account.id()).param("loginId", loginId).query(Integer.class).single();
		assertThat(count).isEqualTo(1);
	}
}
