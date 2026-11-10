package com.deardiary.message.infrastructure;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import com.deardiary.message.domain.InboxMessage;
import com.deardiary.message.domain.MessageEntity;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

@Repository
public class MessageRepository {
	private final MessageJpaRepository messages;
	public MessageRepository(MessageJpaRepository messages) { this.messages = messages; }

	public Optional<MessageEntity> findByKey(UUID senderId, String key) {
		return messages.findBySenderIdAndIdempotencyKey(senderId, key);
	}

	public void assignPending(UUID userId, byte[] hmac) { messages.assignPending(userId, hmac); }
	public void save(MessageEntity message) { messages.saveAndFlush(message); }

	public List<InboxMessage> inbox(UUID userId, OffsetDateTime before, UUID beforeId, int size) {
		var page = PageRequest.of(0, size);
		return before == null ? messages.findInbox(userId, page)
			: messages.findInboxBefore(userId, before, beforeId, page);
	}
}
