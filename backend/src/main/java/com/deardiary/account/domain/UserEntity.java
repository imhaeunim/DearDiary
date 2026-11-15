package com.deardiary.account.domain;

import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "users", schema = "app")
public class UserEntity {
	@Id
	private UUID id;
	@Column(nullable = false, length = 30)
	private String nickname;
	@Column(nullable = false, length = 20)
	private String status;
	@Column(nullable = false, length = 20)
	private String role;
	@Column(name = "accepts_messages", nullable = false)
	private boolean acceptsMessages;
	@Column(name = "public_id", length = 30)
	private String publicId;

	protected UserEntity() {}

	public UserEntity(UUID id, String nickname) {
		this.id = id;
		this.nickname = nickname;
		this.status = "ACTIVE";
		this.role = "USER";
		this.acceptsMessages = true;
	}

	public Account toAccount() {
		return new Account(id, nickname, role, acceptsMessages, publicId);
	}

	public void setPublicId(String publicId) { this.publicId = publicId; }
	public void updateSettings(String nickname, boolean acceptsMessages) {
		this.nickname = nickname;
		this.acceptsMessages = acceptsMessages;
	}

	public boolean isActive() { return "ACTIVE".equals(status); }
}
