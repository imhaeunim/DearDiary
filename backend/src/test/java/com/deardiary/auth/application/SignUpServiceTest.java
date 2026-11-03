package com.deardiary.auth.application;

import com.deardiary.auth.domain.SignUpCommand;
import com.deardiary.auth.domain.SignedUpAccount;
import com.deardiary.auth.infrastructure.SignUpRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;

import com.deardiary.phone.application.PhoneNormalizer;
import com.deardiary.phone.application.PhoneProtector;
import com.deardiary.phone.application.ProtectedPhone;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

class SignUpServiceTest {

	private final SignUpRepository repository = mock(SignUpRepository.class);
	private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
	private final PhoneNormalizer phoneNormalizer = mock(PhoneNormalizer.class);
	private final PhoneProtector phoneProtector = mock(PhoneProtector.class);
	private final SignUpService service = new SignUpService(
		repository,
		passwordEncoder,
		phoneNormalizer,
		phoneProtector
	);

	@Test
	void createsAUserWithCredentialsAndProtectedPhone() {
		when(phoneNormalizer.normalizeKoreanMobile("010-1234-5678"))
			.thenReturn("+821012345678");
		when(passwordEncoder.encode("password123")).thenReturn("password-hash");
		ProtectedPhone protectedPhone = new ProtectedPhone(new byte[] {1}, new byte[] {2}, (short) 1);
		when(phoneProtector.protect("+821012345678")).thenReturn(protectedPhone);

		SignedUpAccount account = service.signUp(new SignUpCommand(
			"  User.Name  ",
			"password123",
			"  새 사용자  ",
			"010-1234-5678"
		));

		assertThat(account.loginId()).isEqualTo("user.name");
		assertThat(account.nickname()).isEqualTo("새 사용자");
		assertThat(account.phoneNumber()).isEqualTo("+821012345678");
		ArgumentCaptor<UUID> id = ArgumentCaptor.forClass(UUID.class);
		verify(repository).createUser(id.capture(), org.mockito.ArgumentMatchers.eq("새 사용자"));
		verify(repository).createCredentials(id.getValue(), "user.name", "password-hash");
		verify(repository).createUnverifiedPhone(id.getValue(), protectedPhone);
	}
}
