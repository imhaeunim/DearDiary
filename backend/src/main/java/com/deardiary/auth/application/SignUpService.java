package com.deardiary.auth.application;

import com.deardiary.auth.domain.SignUpCommand;
import com.deardiary.auth.domain.SignedUpAccount;
import com.deardiary.auth.infrastructure.SignUpRepository;
import com.deardiary.account.application.CurrentAccountService;
import com.deardiary.message.application.PendingMessageDelivery;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

import com.deardiary.phone.application.PhoneNormalizer;
import com.deardiary.phone.application.PhoneProtector;
import com.deardiary.phone.application.UnverifiedPhonePolicy;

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
	private final PendingMessageDelivery pendingMessages;
	private final UnverifiedPhonePolicy unverifiedPhonePolicy;

	public SignUpService(
		SignUpRepository repository,
		PasswordEncoder passwordEncoder,
		PhoneNormalizer phoneNormalizer,
		PhoneProtector phoneProtector,
		PendingMessageDelivery pendingMessages,
		UnverifiedPhonePolicy unverifiedPhonePolicy
	) {
		this.repository = repository;
		this.passwordEncoder = passwordEncoder;
		this.phoneNormalizer = phoneNormalizer;
		this.phoneProtector = phoneProtector;
		this.pendingMessages = pendingMessages;
		this.unverifiedPhonePolicy = unverifiedPhonePolicy;
	}

	@Transactional
	public SignedUpAccount signUp(SignUpCommand command) {
		String loginId = command.loginId().trim().toLowerCase(Locale.ROOT);
		String nickname = command.nickname().trim();
		String publicId = CurrentAccountService.normalizeNewPublicId(command.publicId());
		String phoneNumber = null;
		if (command.phoneNumber() != null) {
			try {
				phoneNumber = phoneNormalizer.normalizeKoreanMobile(command.phoneNumber());
			} catch (IllegalArgumentException exception) {
				throw new InvalidSignUpException(exception.getMessage());
			}
		}
		if (command.password().getBytes(StandardCharsets.UTF_8).length > 72) {
			throw new InvalidSignUpException("password must be at most 72 UTF-8 bytes");
		}

		UUID userId = UUID.randomUUID();
		var protectedPhone = phoneNumber == null ? null : phoneProtector.protect(phoneNumber);
		if (protectedPhone != null) pendingMessages.lockPhone(protectedPhone.hmac());
		try {
			repository.createUser(userId, nickname, publicId);
			repository.createCredentials(userId, loginId, passwordEncoder.encode(command.password()));
			if (protectedPhone != null) repository.createUnverifiedPhone(userId, protectedPhone);
			if (protectedPhone != null && unverifiedPhonePolicy.allowForLocalTesting()) {
				pendingMessages.deliver(userId, protectedPhone.hmac());
			}
		}
		catch (DataIntegrityViolationException exception) {
			throw new SignUpConflictException();
		}

		return new SignedUpAccount(userId, loginId, nickname, phoneNumber, "USER");
	}

	@Transactional(readOnly = true)
	public boolean loginIdAvailable(String loginId) {
		if (loginId == null || !loginId.matches("^[A-Za-z0-9][A-Za-z0-9._-]{3,29}$")) throw new InvalidSignUpException("Invalid login ID");
		return !repository.loginIdExists(loginId.toLowerCase(Locale.ROOT));
	}

	@Transactional(readOnly = true)
	public boolean publicIdAvailable(String publicId) {
		return !repository.publicIdExists(CurrentAccountService.normalizeNewPublicId(publicId));
	}

	@Transactional(readOnly = true)
	public String suggestPublicId() {
		String candidate;
		do {
			candidate = SignUpCommand.generatePublicId();
		} while (repository.publicIdExists(candidate));
		return candidate;
	}
}
