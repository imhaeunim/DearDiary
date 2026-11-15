package com.deardiary.auth.domain;

import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "password_credentials", schema = "app")
public class PasswordCredentialEntity {
	@Id
	@Column(name = "user_id")
	private UUID userId;
	@Column(name = "login_id", nullable = false, length = 30)
	private String loginId;
	@Column(name = "password_hash", nullable = false, length = 100)
	private String passwordHash;

	protected PasswordCredentialEntity() {}

	public PasswordCredentialEntity(UUID userId, String loginId, String passwordHash) {
		this.userId = userId;
		this.loginId = loginId;
		this.passwordHash = passwordHash;
	}

	public UUID userId() { return userId; }
	public String loginId() { return loginId; }

	public String passwordHash() { return passwordHash; }
	public void changePasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
}
