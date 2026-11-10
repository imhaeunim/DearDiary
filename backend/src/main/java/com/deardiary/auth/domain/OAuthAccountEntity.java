package com.deardiary.auth.domain;

import java.time.OffsetDateTime;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "oauth_accounts", schema = "app")
public class OAuthAccountEntity {
	@Id
	private UUID id;
	@Column(name = "user_id", nullable = false)
	private UUID userId;
	@Column(nullable = false, length = 30)
	private String provider;
	@Column(name = "provider_user_id", nullable = false, length = 255)
	private String providerUserId;
	@Column(name = "created_at", insertable = false, updatable = false)
	private OffsetDateTime createdAt;
	@Column(name = "last_login_at")
	private OffsetDateTime lastLoginAt;

	protected OAuthAccountEntity() {}

	public OAuthAccountEntity(UUID userId, String provider, String providerUserId) {
		this.id = UUID.randomUUID();
		this.userId = userId;
		this.provider = provider;
		this.providerUserId = providerUserId;
	}

	public UUID userId() { return userId; }
}
