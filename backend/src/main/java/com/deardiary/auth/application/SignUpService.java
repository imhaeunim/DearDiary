package com.deardiary.auth.application;

import com.deardiary.auth.domain.SignUpCommand;
import com.deardiary.auth.domain.SignedUpAccount;
import com.deardiary.auth.infrastructure.SignUpRepository;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

import com.deardiary.phone.application.PhoneNormalizer;
import com.deardiary.phone.application.PhoneProtector;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SignUpService {

	private final SignUpRepository repository;
	private final PasswordEncoder passwordEncoder;
	private final PhoneNormalizer phoneNormalizer;
	private final PhoneProtector phoneProtector;

	public SignUpService(
		SignUpRepository repository,
		PasswordEncoder passwordEncoder,
		PhoneNormalizer phoneNormalizer,
		PhoneProtector phoneProtector
	) {
		this.repository = repository;
		this.passwordEncoder = passwordEncoder;
		this.phoneNormalizer = phoneNormalizer;
		this.phoneProtector = phoneProtector;
	}

	@Transactional
	public SignedUpAccount signUp(SignUpCommand command) {
		String loginId = command.loginId().trim().toLowerCase(Locale.ROOT);
		String nickname = command.nickname().trim();
		String phoneNumber;
		try {
			phoneNumber = phoneNormalizer.normalizeKoreanMobile(command.phoneNumber());
		}
		catch (IllegalArgumentException exception) {
			throw new InvalidSignUpException(exception.getMessage());
		}
		if (command.password().getBytes(StandardCharsets.UTF_8).length > 72) {
			throw new InvalidSignUpException("password must be at most 72 UTF-8 bytes");
		}

		UUID userId = UUID.randomUUID();
		try {
			repository.createUser(userId, nickname);
			repository.createCredentials(userId, loginId, passwordEncoder.encode(command.password()));
			repository.createUnverifiedPhone(userId, phoneProtector.protect(phoneNumber));
		}
		catch (DataIntegrityViolationException exception) {
			throw new SignUpConflictException();
		}

		return new SignedUpAccount(userId, loginId, nickname, phoneNumber, "USER");
	}
}
