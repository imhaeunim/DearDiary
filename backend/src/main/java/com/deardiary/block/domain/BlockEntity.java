package com.deardiary.block.domain;

import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

@Entity
@IdClass(BlockId.class)
@Table(name = "blocks", schema = "app")
public class BlockEntity {
	@Id
	@Column(name = "blocker_id")
	private UUID blockerId;
	@Id
	@Column(name = "blocked_id")
	private UUID blockedId;
	@Column(name = "block_ref", nullable = false, unique = true)
	private UUID blockRef;
	@Column(nullable = false, length = 20)
	private String mode;
	@Column(name = "source_message_id")
	private UUID sourceMessageId;
	protected BlockEntity() {}
	public BlockEntity(UUID blockerId, UUID blockedId, String mode, UUID sourceMessageId) {
		this.blockerId = blockerId;
		this.blockedId = blockedId;
		this.blockRef = UUID.randomUUID();
		this.mode = mode;
		this.sourceMessageId = sourceMessageId;
	}
	public UUID blockRef() { return blockRef; }
	public String mode() { return mode; }
	public UUID sourceMessageId() { return sourceMessageId; }
	public void changeMode(String mode) { this.mode = mode; }
}
