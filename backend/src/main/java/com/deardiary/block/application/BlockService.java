package com.deardiary.block.application;

import java.util.UUID;
import com.deardiary.block.infrastructure.BlockJpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BlockService {
	private final BlockJpaRepository blocks;
	public BlockService(BlockJpaRepository blocks) { this.blocks = blocks; }

	@Transactional(readOnly = true)
	public boolean isBlocked(UUID first, UUID second) { return blocks.existsBetween(first, second); }
}
