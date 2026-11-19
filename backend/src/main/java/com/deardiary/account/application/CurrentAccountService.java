package com.deardiary.account.application;

import java.util.Optional;
import java.util.Locale;
import java.util.UUID;

import com.deardiary.account.domain.Account;
import com.deardiary.account.infrastructure.AccountRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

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

	@Transactional
	public Optional<Account> findActiveAccountForUpdate(UUID userId) {
		return accounts.findActiveByIdForUpdate(userId);
	}

	@Transactional(readOnly = true)
	public Optional<Account> findByPublicId(String publicId) {
		return accounts.findActiveByPublicId(normalizePublicId(publicId));
	}

	@Transactional
	public Account setPublicId(UUID userId, String publicId) {
		String normalized = normalizeNewPublicId(publicId);
		try {
			return accounts.setPublicId(userId, normalized)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
		} catch (DataIntegrityViolationException exception) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Public ID already in use");
		}
	}

	public static String normalizeNewPublicId(String input) {
		if (input != null && input.startsWith("@")) input = input.substring(1);
		if (input == null || !input.matches("^[A-Za-z]{4,30}$")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Public ID must contain only English letters");
		}
		return input.toLowerCase(Locale.ROOT);
	}

	public static String normalizePublicId(String input) {
		if (input != null && input.startsWith("@")) input = input.substring(1);
		if (input == null || !input.matches("^[A-Za-z0-9][A-Za-z0-9._-]{3,29}$")) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid public ID");
		}
		return input.toLowerCase(Locale.ROOT);
	}
}
