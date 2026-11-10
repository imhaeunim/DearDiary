package com.deardiary.block.domain;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class BlockId implements Serializable {
	private UUID blockerId;
	private UUID blockedId;
	public BlockId() {}
	public BlockId(UUID blockerId, UUID blockedId) {
		this.blockerId = blockerId;
		this.blockedId = blockedId;
	}
	@Override public boolean equals(Object other) {
		return other instanceof BlockId that && Objects.equals(blockerId, that.blockerId)
			&& Objects.equals(blockedId, that.blockedId);
	}
	@Override public int hashCode() { return Objects.hash(blockerId, blockedId); }
}
