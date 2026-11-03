package com.deardiary.account.infrastructure;

import java.util.Optional;
import java.util.UUID;

import com.deardiary.account.domain.Account;
import com.deardiary.account.domain.UserEntity;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;

@Repository
public class AccountRepository {

	private final EntityManager entityManager;

	public AccountRepository(EntityManager entityManager) {
		this.entityManager = entityManager;
	}

	public Optional<Account> findActiveById(UUID id) {
		return entityManager.createQuery(
			"select u from UserEntity u where u.id = :id and u.status = 'ACTIVE'", UserEntity.class)
			.setParameter("id", id)
			.getResultStream()
			.findFirst()
			.map(UserEntity::toAccount);
	}
}
