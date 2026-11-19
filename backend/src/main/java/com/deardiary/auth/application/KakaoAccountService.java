package com.deardiary.auth.application;

import com.deardiary.account.domain.Account;
import com.deardiary.account.infrastructure.AccountRepository;
import com.deardiary.auth.domain.OAuthAccountEntity;
import com.deardiary.auth.domain.SignUpCommand;
import com.deardiary.auth.infrastructure.OAuthAccountRepository;
import com.deardiary.auth.infrastructure.SignUpRepository;
import jakarta.persistence.EntityManager;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;
import org.springframework.security.authentication.DisabledException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KakaoAccountService {
	private final OAuthAccountRepository identities;
	private final AccountRepository accounts;
	private final SignUpRepository signup;
	private final EntityManager entityManager;

	public KakaoAccountService(OAuthAccountRepository identities, AccountRepository accounts,
		SignUpRepository signup, EntityManager entityManager) {
		this.identities = identities;
		this.accounts = accounts;
		this.signup = signup;
		this.entityManager = entityManager;
	}

	@Transactional
	public Account signIn(String providerUserId, String nickname) {
		if (providerUserId == null || !providerUserId.matches("[0-9]{1,30}")) {
			throw new IllegalArgumentException("Invalid Kakao user ID");
		}
		// Serialize the first login for this provider identity across application instances.
		entityManager.createNativeQuery("select 1 from (select pg_advisory_xact_lock(:key)) as acquired")
			.setParameter("key", lockKey(providerUserId)).getSingleResult();
		var identity = identities.findByProviderAndProviderUserId("KAKAO", providerUserId);
		if (identity.isPresent()) {
			return accounts.findActiveById(identity.get().userId())
				.orElseThrow(() -> new DisabledException("Account is not active"));
		}
		String displayName = nickname == null ? "" : nickname.strip();
		if (displayName.isEmpty()) displayName = "카카오 친구";
		if (displayName.codePointCount(0, displayName.length()) > 30) {
			displayName = displayName.substring(0, displayName.offsetByCodePoints(0, 30));
		}
		String publicId;
		do { publicId = SignUpCommand.generatePublicId(); } while (signup.publicIdExists(publicId));
		UUID userId = UUID.randomUUID();
		signup.createUser(userId, displayName, publicId);
		identities.saveAndFlush(new OAuthAccountEntity(userId, "KAKAO", providerUserId));
		return accounts.findActiveById(userId).orElseThrow();
	}

	private static long lockKey(String providerUserId) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256")
				.digest(("KAKAO:" + providerUserId).getBytes(StandardCharsets.UTF_8));
			return ByteBuffer.wrap(digest).getLong();
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException(exception);
		}
	}
}
