package com.deardiary.block.application;

import java.util.UUID;
import com.deardiary.block.infrastructure.BlockJpaRepository;
import com.deardiary.block.domain.BlockEntity;
import com.deardiary.block.domain.BlockId;
import com.deardiary.message.infrastructure.MessageRepository;
import com.deardiary.account.application.CurrentAccountService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BlockService {
	private final BlockJpaRepository blocks;
	private final MessageRepository messages;
	private final CurrentAccountService accounts;
	public BlockService(BlockJpaRepository blocks, MessageRepository messages, CurrentAccountService accounts) {
		this.blocks = blocks; this.messages = messages; this.accounts = accounts;
	}

	@Transactional(readOnly = true)
	public boolean isBlocked(UUID first, UUID second, boolean anonymous) { return blocks.existsBetween(first, second, anonymous); }

	@Transactional
	public BlockView setFromMessage(UUID userId, UUID messageId, String mode) {
		if (!"ANONYMOUS".equals(mode) && !"ALL".equals(mode)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
		accounts.findActiveAccountForUpdate(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
		var message = messages.findReceived(messageId, userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (message.senderId() == null)
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Guest diaries cannot be blocked by account");
		var key = new BlockId(userId, message.senderId());
		var block = blocks.findById(key).orElseGet(() -> new BlockEntity(userId, message.senderId(), mode, messageId));
		if ("ALL".equals(block.mode()) && "ANONYMOUS".equals(mode))
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Unblock all before applying anonymous-only block");
		block.changeMode(mode);
		blocks.saveAndFlush(block);
		return new BlockView(block.blockRef(), block.mode(), block.sourceMessageId());
	}

	@Transactional(readOnly = true)
	public List<BlockView> list(UUID userId) {
		accounts.findActiveAccount(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
		return blocks.findByBlockerId(userId).stream().map(b -> new BlockView(b.blockRef(), b.mode(), b.sourceMessageId())).toList();
	}

	@Transactional
	public void unblock(UUID userId, UUID blockRef) {
		accounts.findActiveAccountForUpdate(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
		var block = blocks.findByBlockRefAndBlockerId(blockRef, userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		blocks.delete(block);
	}
	public record BlockView(UUID blockId, String mode, UUID messageId) {}
}
