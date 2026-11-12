package com.deardiary.message.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import com.deardiary.account.application.CurrentAccountService;
import com.deardiary.block.application.BlockService;
import com.deardiary.message.domain.InboxMessage;
import com.deardiary.message.domain.MessageEntity;
import com.deardiary.message.domain.MessageDetail;
import com.deardiary.message.domain.SentMessageItem;
import com.deardiary.message.infrastructure.MessageRepository;
import com.deardiary.phone.application.PhoneNormalizer;
import com.deardiary.phone.application.PhoneAddressLock;
import com.deardiary.phone.application.PhoneProtector;
import com.deardiary.phone.application.PhoneRecipientService;
import com.deardiary.phone.application.UnverifiedPhonePolicy;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MessageService {
	private final MessageRepository messages;
	private final CurrentAccountService accounts;
	private final PhoneNormalizer normalizer;
	private final PhoneProtector protector;
	private final PhoneAddressLock phoneLock;
	private final UnverifiedPhonePolicy unverifiedPhonePolicy;
	private final PhoneRecipientService phoneRecipients;
	private final BlockService blocks;
	private final DailySendLimit dailySendLimit;

	public MessageService(MessageRepository messages, CurrentAccountService accounts, PhoneNormalizer normalizer,
		PhoneProtector protector, PhoneAddressLock phoneLock, UnverifiedPhonePolicy unverifiedPhonePolicy,
		PhoneRecipientService phoneRecipients, BlockService blocks, DailySendLimit dailySendLimit) {
		this.messages = messages;
		this.accounts = accounts;
		this.normalizer = normalizer;
		this.protector = protector;
		this.phoneLock = phoneLock;
		this.unverifiedPhonePolicy = unverifiedPhonePolicy;
		this.phoneRecipients = phoneRecipients;
		this.blocks = blocks;
		this.dailySendLimit = dailySendLimit;
	}

	@Transactional
	public SendResult send(UUID senderId, String phone, String body, boolean anonymous, String key) {
		return send(senderId, phone, null, body, anonymous, key);
	}

	@Transactional
	public SendResult send(UUID senderId, String phone, String publicId, String body, boolean anonymous, String key) {
		return send(senderId, phone, publicId, body, anonymous, null, key);
	}

	@Transactional
	public SendResult send(UUID senderId, String phone, String publicId, String body, boolean anonymous, String displayName, String key) {
		return sendWithImage(senderId, phone, publicId, body, anonymous, displayName, key, null);
	}

	@Transactional
	public SendResult sendWithImage(UUID senderId, String phone, String publicId, String body, boolean anonymous, String displayName, String key, byte[] imageHash) {
		validateKey(key);
		String alias = normalizeAlias(anonymous, displayName);
		boolean hasPhone = phone != null && !phone.isBlank();
		boolean hasPublicId = publicId != null && !publicId.isBlank();
		if (hasPhone == hasPublicId) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide exactly one recipient");
		}
		byte[] hmac = null;
		String normalizedPublicId = null;
		if (hasPhone) {
			try {
				hmac = protector.searchHmac(normalizer.normalizeKoreanMobile(phone));
			} catch (IllegalArgumentException exception) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid phone number");
			}
		} else {
			normalizedPublicId = CurrentAccountService.normalizePublicId(publicId);
		}
		byte[] target = hasPhone ? hmac : ("public-id:" + normalizedPublicId).getBytes(StandardCharsets.UTF_8);
		byte[] fingerprint = fingerprint(target, body, anonymous, alias, imageHash);
		var sender = accounts.findActiveAccountForUpdate(senderId)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
		var existing = messages.findByKey(senderId, key);
		if (existing.isPresent()) {
			if (!MessageDigest.isEqual(fingerprint, existing.get().requestFingerprint())) {
				throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency key already used");
			}
			return new SendResult(existing.get(), false);
		}
		UUID recipient;
		if (hasPhone) {
			phoneLock.lock(hmac);
			var binding = phoneRecipients.findRecipient(hmac);
			recipient = binding.map(value -> value.id()).orElse(null);
			if (recipient != null) {
			if (recipient.equals(senderId)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot send to yourself");
			}
			if (!"ACTIVE".equals(binding.get().status()) || !binding.get().acceptsMessages()
				|| blocks.isBlocked(senderId, recipient, anonymous)) {
				throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipient unavailable");
			}
			if ("UNVERIFIED".equals(binding.get().verificationSource())
				&& !unverifiedPhonePolicy.allowForLocalTesting()) {
				recipient = null;
			}
			}
		} else {
			var targetAccount = accounts.findByPublicId(normalizedPublicId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipient unavailable"));
			recipient = targetAccount.id();
			if (recipient.equals(senderId)) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot send to yourself");
			}
			if (!targetAccount.acceptsMessages() || blocks.isBlocked(senderId, recipient, anonymous)) {
				throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipient unavailable");
			}
		}
		dailySendLimit.record(senderId);
		MessageEntity message = new MessageEntity(senderId, recipient, recipient == null ? hmac : null, body,
			anonymous ? (alias == null ? "익명" : alias) : sender.nickname(), key, anonymous, fingerprint);
		messages.save(message);
		return new SendResult(message, true);
	}

	@Transactional
	public SendResult reply(UUID userId, UUID originalId, String body, boolean anonymous, String displayName, String key) {
		return replyWithImage(userId, originalId, body, anonymous, displayName, key, null);
	}

	@Transactional
	public SendResult replyWithImage(UUID userId, UUID originalId, String body, boolean anonymous, String displayName, String key, byte[] imageHash) {
		validateKey(key);
		String alias = normalizeAlias(anonymous, displayName);
		var sender = accounts.findActiveAccountForUpdate(userId)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
		var original = messages.findReceived(originalId, userId)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		byte[] fingerprint = fingerprint(("reply:" + originalId).getBytes(StandardCharsets.UTF_8), body, anonymous, alias, imageHash);
		var existing = messages.findByKey(userId, key);
		if (existing.isPresent()) {
			if (!MessageDigest.isEqual(fingerprint, existing.get().requestFingerprint()))
				throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency key already used");
			return new SendResult(existing.get(), false);
		}
		UUID recipientId = original.senderId();
		var recipient = accounts.findActiveAccount(recipientId)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (!recipient.acceptsMessages() || blocks.isBlocked(userId, recipientId, anonymous))
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
		dailySendLimit.record(userId);
		var message = new MessageEntity(userId, recipientId, null, body,
			anonymous ? (alias == null ? "익명" : alias) : sender.nickname(), key, anonymous, fingerprint);
		messages.save(message);
		return new SendResult(message, true);
	}

	@Transactional(readOnly = true)
	public MessageDetail detail(UUID userId, UUID messageId) {
		accounts.findActiveAccount(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
		return messages.detail(messageId, userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
	}

	@Transactional
	public MessageDetail markRead(UUID userId, UUID messageId) {
		accounts.findActiveAccount(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
		messages.markRead(messageId, userId, OffsetDateTime.now(ZoneOffset.UTC));
		return messages.detail(messageId, userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
	}

	@Transactional(readOnly = true)
	public List<SentMessageItem> sent(UUID userId, OffsetDateTime before, UUID beforeId, int limit) {
		accounts.findActiveAccount(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
		return messages.sent(userId, before, beforeId, limit);
	}

	@Transactional
	public void delete(UUID userId, UUID messageId) {
		accounts.findActiveAccount(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
		if (messages.deleteForUser(messageId, userId, OffsetDateTime.now(ZoneOffset.UTC)) == 0)
			throw new ResponseStatusException(HttpStatus.NOT_FOUND);
	}

	private void validateKey(String key) {
		if (key == null || key.isBlank() || key.length() > 100 || !key.matches("[A-Za-z0-9._:-]+"))
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Idempotency-Key");
	}

	private String normalizeAlias(boolean anonymous, String displayName) {
		if (displayName == null) return null;
		String alias = displayName.strip();
		if (!anonymous || alias.isBlank() || alias.length() > 30)
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid anonymous sender name");
		return alias;
	}

	@Transactional(readOnly = true)
	public List<InboxMessage> inbox(UUID userId, OffsetDateTime before, UUID beforeId, int limit) {
		accounts.findActiveAccount(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
		return messages.inbox(userId, before, beforeId, limit);
	}

	private byte[] fingerprint(byte[] phoneHmac, String body, boolean anonymous, String alias) {
		return fingerprint(phoneHmac, body, anonymous, alias, null);
	}

	private byte[] fingerprint(byte[] phoneHmac, String body, boolean anonymous, String alias, byte[] imageHash) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			digest.update(phoneHmac);
			digest.update((byte) (anonymous ? 1 : 0));
			if (imageHash != null) { digest.update((byte) 0xfe); digest.update(imageHash); }
			if (alias == null) return digest.digest(body.getBytes(StandardCharsets.UTF_8));
			digest.update((byte) 0xff);
			digest.update(alias.getBytes(StandardCharsets.UTF_8));
			digest.update((byte) 0);
			return digest.digest(body.getBytes(StandardCharsets.UTF_8));
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException(exception);
		}
	}

	public record SendResult(MessageEntity message, boolean created) {}
}
