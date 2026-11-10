package com.deardiary.block.api;

import java.util.List;
import java.util.UUID;
import com.deardiary.block.application.BlockService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
class BlockController {
	private final BlockService blocks;
	BlockController(BlockService blocks) { this.blocks = blocks; }

	@PutMapping("/api/messages/{messageId}/block")
	BlockService.BlockView set(@AuthenticationPrincipal UUID userId, @PathVariable UUID messageId, @RequestBody BlockRequest request) {
		return blocks.setFromMessage(userId, messageId, request.mode());
	}

	@GetMapping("/api/blocks")
	List<BlockService.BlockView> list(@AuthenticationPrincipal UUID userId) { return blocks.list(userId); }

	@DeleteMapping("/api/blocks/{blockId}")
	ResponseEntity<Void> delete(@AuthenticationPrincipal UUID userId, @PathVariable UUID blockId) {
		blocks.unblock(userId, blockId);
		return ResponseEntity.noContent().build();
	}
	record BlockRequest(String mode) {}
}
