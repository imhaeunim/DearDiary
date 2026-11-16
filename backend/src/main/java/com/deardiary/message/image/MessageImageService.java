package com.deardiary.message.image;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import com.deardiary.message.application.MessageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MessageImageService {
	private static final Logger log = LoggerFactory.getLogger(MessageImageService.class);
	private final MessageService messages;
	private final ImageProcessor processor;
	private final R2Storage storage;
	private final JdbcClient jdbc;
	public MessageImageService(MessageService messages, ImageProcessor processor, R2Storage storage, JdbcClient jdbc) {
		this.messages = messages; this.processor = processor; this.storage = storage; this.jdbc = jdbc;
	}

	@Transactional
	public MessageService.SendResult send(UUID sender, String recipient, String body, boolean anonymous,
		String displayName, String requestKey, byte[] bytes) {
		var image = processor.process(bytes);
		byte[] hash;
		try { hash = MessageDigest.getInstance("SHA-256").digest(bytes); }
		catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
		var result = messages.sendWithImage(sender, null, recipient, body, anonymous, displayName, requestKey, hash);
		if (!result.created()) return result;
		int changed = jdbc.sql("""
			INSERT INTO app.daily_image_send_counters(sender_id,counter_date,sent_count) VALUES (:id,:day,1)
			ON CONFLICT (sender_id,counter_date) DO UPDATE SET sent_count = app.daily_image_send_counters.sent_count + 1
			WHERE app.daily_image_send_counters.sent_count < 5
			""").param("id", sender).param("day", LocalDate.now(ZoneId.of("Asia/Seoul"))).update();
		if (changed == 0) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Daily image limit reached");
		store(result, sender, image);
		return result;
	}

	@Transactional
	public MessageService.SendResult sendGuest(String recipient, String body, String displayName, boolean anonymous,
		String requestKey, byte[] bytes) {
		var image = processor.process(bytes);
		var result = messages.sendAsGuest(recipient, body, displayName, anonymous, requestKey);
		store(result, result.message().recipientId(), image);
		return result;
	}

	private void store(MessageService.SendResult result, UUID owner, ImageProcessor.ProcessedImage image) {
		UUID mediaId = UUID.randomUUID();
		String objectKey = storage.key(mediaId);
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override public void afterCompletion(int status) {
				if (status == STATUS_ROLLED_BACK) {
					try { storage.delete(objectKey); } catch (RuntimeException ex) { log.warn("Could not clean up orphan image {}", mediaId); }
				}
			}
		});
		storage.put(objectKey, image.bytes(), image.contentType());
		jdbc.sql("INSERT INTO app.media_objects(id,owner_id,object_key,content_type,size_bytes,width,height) VALUES (:id,:owner,:key,:type,:size,:width,:height)")
			.param("id", mediaId).param("owner", owner).param("key", objectKey).param("type", image.contentType())
			.param("size", image.bytes().length).param("width", image.width()).param("height", image.height()).update();
		jdbc.sql("INSERT INTO app.message_images(message_id,media_id) VALUES (:message,:media)")
			.param("message", result.message().id()).param("media", mediaId).update();
	}

	public ImageFile privateImage(UUID userId, UUID messageId) {
		var result = jdbc.sql("""
			SELECT o.object_key,o.content_type FROM app.message_images i JOIN app.media_objects o ON o.id=i.media_id
			JOIN app.messages m ON m.id=i.message_id JOIN app.users u ON u.id=:user AND u.status='ACTIVE' WHERE m.id=:id AND
			((m.sender_id=:user AND m.sender_deleted_at IS NULL) OR (m.recipient_id=:user AND m.recipient_deleted_at IS NULL))
			""").param("id", messageId).param("user", userId)
			.query((rs,n) -> new ImageMetadata(rs.getString(1),rs.getString(2))).optional()
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		return new ImageFile(storage.get(result.key()), result.type());
	}
	public boolean hasImage(UUID messageId) {
		return jdbc.sql("SELECT EXISTS(SELECT 1 FROM app.message_images WHERE message_id=:id)")
			.param("id", messageId).query(Boolean.class).single();
	}
	public java.util.Set<UUID> imageIds(java.util.List<UUID> messageIds) {
		if (messageIds.isEmpty()) return java.util.Set.of();
		return new java.util.HashSet<>(jdbc.sql("SELECT message_id FROM app.message_images WHERE message_id IN (:ids)")
			.param("ids", messageIds).query(UUID.class).list());
	}
	private record ImageMetadata(String key, String type) {}
	public record ImageFile(byte[] bytes, String contentType) {}
}
