package com.deardiary.auth.infrastructure;

import java.util.UUID;
import com.deardiary.account.domain.UserEntity;
import com.deardiary.auth.domain.PasswordCredentialEntity;
import com.deardiary.phone.application.ProtectedPhone;
import com.deardiary.phone.domain.PhoneBindingEntity;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;

@Repository
public class SignUpRepository {

	private final EntityManager entityManager;

	public SignUpRepository(EntityManager entityManager) {
		this.entityManager = entityManager;
	}

	public void createUser(UUID userId, String nickname) {
		entityManager.persist(new UserEntity(userId, nickname));
		entityManager.flush();
	}

	public void createCredentials(UUID userId, String loginId, String passwordHash) {
		entityManager.persist(new PasswordCredentialEntity(userId, loginId, passwordHash));
		entityManager.flush();
	}

	public void createUnverifiedPhone(UUID userId, ProtectedPhone phone) {
		entityManager.persist(new PhoneBindingEntity(userId, phone));
		entityManager.flush();
	}
}
