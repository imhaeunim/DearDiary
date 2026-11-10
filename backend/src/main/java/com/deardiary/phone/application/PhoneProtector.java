package com.deardiary.phone.application;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class PhoneProtector {

	private static final int NONCE_LENGTH = 12;
	private static final short KEY_VERSION = 1;

	private final String hmacKey;
	private final String encryptionKey;
	private final SecureRandom secureRandom = new SecureRandom();

	public PhoneProtector(
		@Value("${PHONE_HMAC_KEY:}") String hmacKey,
		@Value("${PHONE_ENCRYPTION_KEY:}") String encryptionKey
	) {
		this.hmacKey = hmacKey;
		this.encryptionKey = encryptionKey;
	}

	public ProtectedPhone protect(String normalizedPhone) {
		try {
			byte[] encryptionKeyBytes = decodeKey(encryptionKey, "PHONE_ENCRYPTION_KEY", 32);
			byte[] hmac = searchHmac(normalizedPhone);

			byte[] nonce = new byte[NONCE_LENGTH];
			secureRandom.nextBytes(nonce);
			Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(
				Cipher.ENCRYPT_MODE,
				new SecretKeySpec(encryptionKeyBytes, "AES"),
				new GCMParameterSpec(128, nonce)
			);
			byte[] encrypted = cipher.doFinal(normalizedPhone.getBytes(StandardCharsets.UTF_8));
			byte[] ciphertext = ByteBuffer.allocate(NONCE_LENGTH + encrypted.length)
				.put(nonce)
				.put(encrypted)
				.array();

			return new ProtectedPhone(hmac, ciphertext, KEY_VERSION);
		}
		catch (GeneralSecurityException exception) {
			throw new IllegalStateException("Could not protect phone number", exception);
		}
	}

	public byte[] searchHmac(String normalizedPhone) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(decodeKey(hmacKey, "PHONE_HMAC_KEY", 32), "HmacSHA256"));
			return mac.doFinal(normalizedPhone.getBytes(StandardCharsets.UTF_8));
		}
		catch (GeneralSecurityException exception) {
			throw new IllegalStateException("Could not calculate phone lookup", exception);
		}
	}

	private byte[] decodeKey(String encoded, String name, int requiredLength) {
		if (encoded.isBlank()) {
			throw new IllegalStateException(name + " must be configured");
		}
		try {
			byte[] decoded = Base64.getDecoder().decode(encoded);
			if (decoded.length != requiredLength) {
				throw new IllegalStateException(name + " must decode to " + requiredLength + " bytes");
			}
			return decoded;
		}
		catch (IllegalArgumentException exception) {
			throw new IllegalStateException(name + " must be valid Base64", exception);
		}
	}
}
