package com.deardiary.auth.infrastructure;

import java.util.UUID;
import com.deardiary.account.domain.UserEntity;
import com.deardiary.account.infrastructure.UserJpaRepository;
import com.deardiary.auth.domain.PasswordCredentialEntity;
import com.deardiary.phone.application.ProtectedPhone;
import com.deardiary.phone.domain.PhoneBindingEntity;
import com.deardiary.phone.infrastructure.PhoneBindingJpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public class SignUpRepository {

	private final UserJpaRepository users;
	private final PasswordCredentialJpaRepository credentials;
	private final PhoneBindingJpaRepository phones;

	public SignUpRepository(UserJpaRepository users, PasswordCredentialJpaRepository credentials,
		PhoneBindingJpaRepository phones) {
		this.users = users;
		this.credentials = credentials;
		this.phones = phones;
	}

	public void createUser(UUID userId, String nickname) {
		users.saveAndFlush(new UserEntity(userId, nickname));
	}

	public void createCredentials(UUID userId, String loginId, String passwordHash) {
		credentials.saveAndFlush(new PasswordCredentialEntity(userId, loginId, passwordHash));
	}

	public void createUnverifiedPhone(UUID userId, ProtectedPhone phone) {
		phones.saveAndFlush(new PhoneBindingEntity(userId, phone));
	}
}
