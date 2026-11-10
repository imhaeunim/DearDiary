package com.deardiary.auth.infrastructure;

import java.util.Optional;

import com.deardiary.auth.domain.PasswordCredentialEntity;
import org.springframework.stereotype.Repository;

@Repository
public class LoginRepository {
	private final PasswordCredentialJpaRepository credentials;

	public LoginRepository(PasswordCredentialJpaRepository credentials) {
		this.credentials = credentials;
	}

	public Optional<PasswordCredentialEntity> findByLoginId(String loginId) {
		return credentials.findByLoginId(loginId);
	}
}
