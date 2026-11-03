package com.deardiary.auth.infrastructure;

import java.util.Optional;

import com.deardiary.auth.domain.PasswordCredentialEntity;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;

@Repository
public class LoginRepository {
	private final EntityManager entityManager;

	public LoginRepository(EntityManager entityManager) {
		this.entityManager = entityManager;
	}

	public Optional<PasswordCredentialEntity> findByLoginId(String loginId) {
		return entityManager.createQuery(
			"select c from PasswordCredentialEntity c where c.loginId = :loginId", PasswordCredentialEntity.class)
			.setParameter("loginId", loginId)
			.getResultStream().findFirst();
	}
}
