package com.deardiary.phone.domain;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import com.deardiary.phone.application.ProtectedPhone;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "phone_bindings", schema = "app")
public class PhoneBindingEntity {
	@Id
	private UUID id;
	@Column(name = "user_id", nullable = false)
	private UUID userId;
	@Column(name = "phone_hmac", nullable = false)
	private byte[] phoneHmac;
	@Column(name = "phone_ciphertext", nullable = false)
	private byte[] phoneCiphertext;
	@Column(name = "encryption_key_version", nullable = false)
	private short encryptionKeyVersion;
	@Column(name = "verification_source", nullable = false, length = 30)
	private String verificationSource;
	@Column(name = "verified_at", nullable = false)
	private OffsetDateTime verifiedAt;
	@Column(name = "revoked_at")
	private OffsetDateTime revokedAt;

	protected PhoneBindingEntity() {}

	public PhoneBindingEntity(UUID userId, ProtectedPhone phone) {
		this.id = UUID.randomUUID();
		this.userId = userId;
		this.phoneHmac = phone.hmac();
		this.phoneCiphertext = phone.ciphertext();
		this.encryptionKeyVersion = phone.keyVersion();
		this.verificationSource = "UNVERIFIED";
		this.verifiedAt = OffsetDateTime.now(ZoneOffset.UTC);
	}
}
