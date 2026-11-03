package com.deardiary.account.application;

import java.util.Optional;
import java.util.UUID;

import com.deardiary.account.domain.Account;
import com.deardiary.account.infrastructure.AccountRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CurrentAccountService {

	private final AccountRepository accounts;

	public CurrentAccountService(AccountRepository accounts) {
		this.accounts = accounts;
	}

	@Transactional(readOnly = true)
	public Optional<Account> findActiveAccount(UUID userId) {
		return accounts.findActiveById(userId);
	}
}
