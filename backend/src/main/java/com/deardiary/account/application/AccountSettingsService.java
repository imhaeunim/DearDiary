package com.deardiary.account.application;

import java.util.UUID;
import java.nio.charset.StandardCharsets;
import com.deardiary.account.domain.Account;
import com.deardiary.account.infrastructure.AccountRepository;
import com.deardiary.auth.domain.PasswordCredentialEntity;
import com.deardiary.auth.infrastructure.PasswordCredentialJpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AccountSettingsService {
	private final AccountRepository accounts;
	private final PasswordCredentialJpaRepository credentials;
	private final PasswordEncoder passwordEncoder;
	public AccountSettingsService(AccountRepository accounts, PasswordCredentialJpaRepository credentials, PasswordEncoder passwordEncoder) {
		this.accounts = accounts; this.credentials = credentials; this.passwordEncoder = passwordEncoder;
	}
	@Transactional(readOnly = true)
	public Settings get(UUID userId) {
		Account account = accounts.findActiveById(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
		String loginId = credentials.findById(userId).map(PasswordCredentialEntity::loginId).orElse(null);
		return new Settings(loginId, account.nickname(), account.publicId(), account.acceptsMessages());
	}
	@Transactional
	public void changePassword(UUID userId, String currentPassword, String newPassword) {
		accounts.findActiveByIdForUpdate(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
		if (newPassword == null || newPassword.isBlank() || newPassword.length() < 8 || newPassword.length() > 64
			|| newPassword.getBytes(StandardCharsets.UTF_8).length > 72)
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid new password");
		var credential = credentials.findById(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (currentPassword == null || currentPassword.getBytes(StandardCharsets.UTF_8).length > 72
			|| !passwordEncoder.matches(currentPassword, credential.passwordHash()))
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current password incorrect");
		if (passwordEncoder.matches(newPassword, credential.passwordHash()))
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "New password must differ");
		credential.changePasswordHash(passwordEncoder.encode(newPassword));
	}
	@Transactional
	public Settings update(UUID userId, String nickname, boolean acceptsMessages) {
		String normalized = nickname == null ? "" : nickname.strip();
		if (normalized.isEmpty() || normalized.length() > 30)
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid nickname");
		Account account = accounts.updateSettings(userId, normalized, acceptsMessages)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
		String loginId = credentials.findById(userId).map(PasswordCredentialEntity::loginId).orElse(null);
		return new Settings(loginId, account.nickname(), account.publicId(), account.acceptsMessages());
	}
	public record Settings(String loginId, String nickname, String publicId, boolean acceptsMessages) {}
}
