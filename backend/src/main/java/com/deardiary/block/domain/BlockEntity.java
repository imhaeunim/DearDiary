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
	protected BlockEntity() {}
}
