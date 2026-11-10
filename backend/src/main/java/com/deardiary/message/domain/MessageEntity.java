package com.deardiary.message.domain;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "messages", schema = "app")
public class MessageEntity {
	@Id
	private UUID id;
	@Column(name = "sender_id", nullable = false)
	private UUID senderId;
	@Column(name = "recipient_id")
	private UUID recipientId;
	@Column(name = "pending_phone_hmac")
	private byte[] pendingPhoneHmac;
	@Column(nullable = false, length = 1000)
	private String body;
	@Column(name = "sender_display_name", nullable = false, length = 30)
	private String senderDisplayName;
	@Column(name = "idempotency_key", nullable = false, length = 100)
	private String idempotencyKey;
	@Column(nullable = false)
	private boolean anonymous;
	@Column(name = "request_fingerprint")
	private byte[] requestFingerprint;
	@Column(name = "created_at", nullable = false)
	private OffsetDateTime createdAt;
	@Column(name = "recipient_deleted_at")
	private OffsetDateTime recipientDeletedAt;
	@Column(name = "sender_deleted_at")
	private OffsetDateTime senderDeletedAt;
	@Column(name = "read_at")
	private OffsetDateTime readAt;

	protected MessageEntity() {}

	public MessageEntity(UUID senderId, UUID recipientId, byte[] pendingPhoneHmac, String body, String displayName,
		String idempotencyKey, boolean anonymous, byte[] requestFingerprint) {
		this.id = UUID.randomUUID();
		this.senderId = senderId;
		this.recipientId = recipientId;
		this.pendingPhoneHmac = pendingPhoneHmac;
		this.body = body;
		this.senderDisplayName = displayName;
		this.idempotencyKey = idempotencyKey;
		this.anonymous = anonymous;
		this.requestFingerprint = requestFingerprint;
		this.createdAt = OffsetDateTime.now(ZoneOffset.UTC);
	}

	public UUID id() { return id; }
	public UUID recipientId() { return recipientId; }
	public UUID senderId() { return senderId; }
	public OffsetDateTime createdAt() { return createdAt; }
	public byte[] requestFingerprint() { return requestFingerprint; }
	public String body() { return body; }
	public String senderDisplayName() { return senderDisplayName; }
	public boolean anonymous() { return anonymous; }
}
