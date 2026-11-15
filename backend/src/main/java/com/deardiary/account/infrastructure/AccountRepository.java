package com.deardiary.account.infrastructure;

import java.util.Optional;
import java.util.UUID;

import com.deardiary.account.domain.Account;
import org.springframework.stereotype.Repository;

@Repository
public class AccountRepository {

	private final UserJpaRepository users;

	public AccountRepository(UserJpaRepository users) {
		this.users = users;
	}

	public Optional<Account> findActiveById(UUID id) {
		return users.findByIdAndStatus(id, "ACTIVE").map(user -> user.toAccount());
	}

	public Optional<Account> findActiveByPublicId(String publicId) {
		return users.findByPublicIdAndStatus(publicId, "ACTIVE").map(user -> user.toAccount());
	}

	public Optional<Account> setPublicId(UUID id, String publicId) {
		var user = users.findByIdForUpdate(id).orElse(null);
		if (user == null || !user.isActive()) return Optional.empty();
		user.setPublicId(publicId);
		users.flush();
		return Optional.of(user.toAccount());
	}

	public Optional<Account> findActiveByIdForUpdate(UUID id) {
		return users.findByIdForUpdate(id).filter(user -> user.isActive()).map(user -> user.toAccount());
	}

	public Optional<Account> updateSettings(UUID id, String nickname, boolean acceptsMessages) {
		var user = users.findByIdForUpdate(id).orElse(null);
		if (user == null || !user.isActive()) return Optional.empty();
		user.updateSettings(nickname, acceptsMessages);
		users.flush();
		return Optional.of(user.toAccount());
	}
}
