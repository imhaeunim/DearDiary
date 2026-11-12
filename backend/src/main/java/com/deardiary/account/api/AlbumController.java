package com.deardiary.account.api;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import com.deardiary.message.image.R2Storage;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class AlbumController {
	private final JdbcClient jdbc;
	private final R2Storage storage;
	public AlbumController(JdbcClient jdbc, R2Storage storage) { this.jdbc = jdbc; this.storage = storage; }

	@PutMapping("/api/messages/{id}/album")
	@Transactional
	public void publish(@AuthenticationPrincipal UUID user, @PathVariable UUID id, @RequestBody PublishRequest request) {
		int changed = jdbc.sql("""
			INSERT INTO app.album_entries(owner_id,message_id,show_sender_name)
			SELECT :user,m.id,:show FROM app.messages m JOIN app.users u ON u.id=m.recipient_id
			WHERE m.id=:id AND m.recipient_id=:user AND m.recipient_deleted_at IS NULL AND u.status='ACTIVE'
			ON CONFLICT(owner_id,message_id) DO UPDATE SET show_sender_name=excluded.show_sender_name
			""").param("user",user).param("id",id).param("show",request.showSenderName()).update();
		if (changed == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
	}
	@DeleteMapping("/api/messages/{id}/album")
	@Transactional
	public ResponseEntity<Void> unpublish(@AuthenticationPrincipal UUID user, @PathVariable UUID id) {
		jdbc.sql("DELETE FROM app.album_entries WHERE owner_id=:user AND message_id=:id").param("user",user).param("id",id).update();
		return ResponseEntity.noContent().build();
	}
	@GetMapping("/api/profiles/{publicId}/album")
	public List<Entry> album(@PathVariable String publicId) {
		return jdbc.sql("""
			SELECT m.id,m.body,CASE WHEN a.show_sender_name THEN m.sender_display_name ELSE NULL END,
			m.created_at, EXISTS(SELECT 1 FROM app.message_images i WHERE i.message_id=m.id)
			FROM app.album_entries a JOIN app.messages m ON m.id=a.message_id
			JOIN app.users u ON u.id=a.owner_id WHERE u.public_id=:publicId AND u.status='ACTIVE'
			AND m.recipient_deleted_at IS NULL ORDER BY a.published_at DESC,m.id DESC LIMIT 100
			""").param("publicId",publicId).query((rs,n) -> {
				UUID id = rs.getObject(1,UUID.class);
				return new Entry(id,rs.getString(2),rs.getString(3),rs.getObject(4,OffsetDateTime.class),
					rs.getBoolean(5) ? "/api/profiles/" + publicId + "/album/" + id + "/image" : null);
			}).list();
	}
	@GetMapping("/api/profiles/{publicId}/album/{messageId}/image")
	public ResponseEntity<byte[]> image(@PathVariable String publicId, @PathVariable UUID messageId) {
		var meta = jdbc.sql("""
			SELECT o.object_key,o.content_type FROM app.album_entries a JOIN app.users u ON u.id=a.owner_id
			JOIN app.messages m ON m.id=a.message_id JOIN app.message_images i ON i.message_id=m.id
			JOIN app.media_objects o ON o.id=i.media_id WHERE u.public_id=:publicId AND u.status='ACTIVE'
			AND m.id=:id AND m.recipient_deleted_at IS NULL
			""").param("publicId",publicId).param("id",messageId)
			.query((rs,n)->new Metadata(rs.getString(1),rs.getString(2))).optional()
			.orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType(meta.type()))
			.header("X-Content-Type-Options","nosniff").body(storage.get(meta.key()));
	}
	record PublishRequest(boolean showSenderName) {}
	record Entry(UUID id,String body,String senderDisplayName,OffsetDateTime createdAt,String imageUrl) {}
	private record Metadata(String key,String type) {}
}
