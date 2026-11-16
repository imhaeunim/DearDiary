package com.deardiary.account.api;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.Base64;
import java.nio.charset.StandardCharsets;
import com.deardiary.message.image.R2Storage;
import com.deardiary.account.application.CurrentAccountService;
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
		lockOwner(user);
		boolean showImage = request.showImage() == null || request.showImage();
		boolean showText = request.showText() == null || request.showText();
		boolean hasImage = jdbc.sql("SELECT EXISTS(SELECT 1 FROM app.message_images WHERE message_id=:id)").param("id", id).query(Boolean.class).single();
		if (!hasImage) { showImage = false; showText = true; }
		if (!showImage && !showText) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
		int changed = jdbc.sql("""
			INSERT INTO app.album_entries(owner_id,message_id,show_sender_name,show_image,show_text,sort_order)
			SELECT :user,m.id,false,:image,:text,(SELECT COALESCE(MAX(sort_order),0)+1 FROM app.album_entries WHERE owner_id=:user)
			FROM app.messages m JOIN app.users u ON u.id=m.recipient_id
			WHERE m.id=:id AND m.recipient_id=:user AND m.recipient_deleted_at IS NULL AND u.status='ACTIVE'
			ON CONFLICT(owner_id,message_id) DO UPDATE SET show_sender_name=false,show_image=excluded.show_image,show_text=excluded.show_text
			""").param("user",user).param("id",id).param("image",showImage).param("text",showText).update();
		if (changed == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
	}
	@DeleteMapping("/api/messages/{id}/album")
	@Transactional
	public ResponseEntity<Void> unpublish(@AuthenticationPrincipal UUID user, @PathVariable UUID id) {
		lockOwner(user);
		jdbc.sql("DELETE FROM app.album_entries WHERE owner_id=:user AND message_id=:id").param("user",user).param("id",id).update();
		return ResponseEntity.noContent().build();
	}
	@GetMapping("/api/profiles/{publicId}/album")
	public AlbumPage album(@PathVariable String publicId, @RequestParam(required = false) String cursor) {
		publicId = CurrentAccountService.normalizePublicId(publicId);
		final String normalizedPublicId = publicId;
		long order = Long.MIN_VALUE;
		UUID afterId = new UUID(0, 0);
		if (cursor != null) {
			try {
				String[] parts = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8).split("\\|", -1);
				if (parts.length != 2) throw new IllegalArgumentException();
				order = Long.parseLong(parts[0]); afterId = UUID.fromString(parts[1]);
			} catch (RuntimeException e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cursor"); }
		}
		List<OrderedEntry> found = jdbc.sql("""
			SELECT m.id,CASE WHEN a.show_text THEN m.body ELSE '' END,
			m.created_at, EXISTS(SELECT 1 FROM app.message_images i WHERE i.message_id=m.id), a.sort_order, a.show_image, a.show_text
			FROM app.album_entries a JOIN app.messages m ON m.id=a.message_id
			JOIN app.users u ON u.id=a.owner_id WHERE u.public_id=:publicId AND u.status='ACTIVE'
			AND m.recipient_deleted_at IS NULL AND (a.sort_order > :order OR (a.sort_order = :order AND m.id > :afterId))
			ORDER BY a.sort_order,m.id LIMIT 21
			""").param("publicId",publicId).param("order",order).param("afterId",afterId).query((rs,n) -> {
				UUID id = rs.getObject(1,UUID.class);
				return new OrderedEntry(new Entry(id,rs.getString(2),rs.getObject(3,OffsetDateTime.class),
					rs.getBoolean(4) && rs.getBoolean(6) ? "/api/profiles/" + normalizedPublicId + "/album/" + id + "/image" : null, rs.getBoolean(4), rs.getBoolean(6), rs.getBoolean(7)), rs.getLong(5));
			}).list();
		List<OrderedEntry> page = found.subList(0, Math.min(20, found.size()));
		String next = null;
		if (found.size() > 20) {
			OrderedEntry last = page.getLast();
			next = Base64.getUrlEncoder().withoutPadding().encodeToString((last.order() + "|" + last.entry().id()).getBytes(StandardCharsets.UTF_8));
		}
		return new AlbumPage(page.stream().map(OrderedEntry::entry).toList(), next);
	}

	@PutMapping("/api/messages/{id}/album/order")
	@Transactional
	public void move(@AuthenticationPrincipal UUID user, @PathVariable UUID id, @RequestBody MoveRequest request) {
		if (request.position() < 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
		lockOwner(user);
		var rank = jdbc.sql("""
			SELECT position, total FROM (
			  SELECT a.message_id, row_number() OVER (ORDER BY a.sort_order,a.message_id) AS position,
			         count(*) OVER () AS total
			  FROM app.album_entries a JOIN app.messages m ON m.id=a.message_id
			  WHERE a.owner_id=:user AND m.recipient_deleted_at IS NULL
			) ranked WHERE message_id=:id
			""").param("user", user).param("id", id)
			.query((rs, n) -> new Rank(rs.getLong(1), rs.getLong(2))).optional()
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
		if (request.position() > rank.total()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
		jdbc.sql("""
			WITH ranked AS (
			  SELECT a.message_id, row_number() OVER (ORDER BY a.sort_order,a.message_id) AS position
			  FROM app.album_entries a JOIN app.messages m ON m.id=a.message_id
			  WHERE a.owner_id=:user AND m.recipient_deleted_at IS NULL
			)
			UPDATE app.album_entries a SET sort_order = CASE
			  WHEN ranked.message_id=:id THEN :target
			  WHEN :current < :target AND ranked.position > :current AND ranked.position <= :target THEN ranked.position-1
			  WHEN :current > :target AND ranked.position >= :target AND ranked.position < :current THEN ranked.position+1
			  ELSE ranked.position END
			FROM ranked WHERE a.owner_id=:user AND a.message_id=ranked.message_id
			""").param("user", user).param("id", id).param("target", request.position()).param("current", rank.position()).update();
	}
	private void lockOwner(UUID user) {
		jdbc.sql("SELECT id FROM app.users WHERE id=:user AND status='ACTIVE' FOR UPDATE").param("user", user)
			.query(UUID.class).optional().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
	}
	@GetMapping("/api/profiles/{publicId}/album/{messageId}/image")
	public ResponseEntity<byte[]> image(@PathVariable String publicId, @PathVariable UUID messageId) {
		publicId = CurrentAccountService.normalizePublicId(publicId);
		var meta = jdbc.sql("""
			SELECT o.object_key,o.content_type FROM app.album_entries a JOIN app.users u ON u.id=a.owner_id
			JOIN app.messages m ON m.id=a.message_id JOIN app.message_images i ON i.message_id=m.id
			JOIN app.media_objects o ON o.id=i.media_id WHERE u.public_id=:publicId AND u.status='ACTIVE'
			AND m.id=:id AND m.recipient_deleted_at IS NULL AND a.show_image
			""").param("publicId",publicId).param("id",messageId)
			.query((rs,n)->new Metadata(rs.getString(1),rs.getString(2))).optional()
			.orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType(meta.type()))
			.header("X-Content-Type-Options","nosniff").body(storage.get(meta.key()));
	}
	record PublishRequest(Boolean showImage, Boolean showText) {}
	record MoveRequest(int position) {}
	record Rank(long position,long total) {}
	record Entry(UUID id,String body,OffsetDateTime createdAt,String imageUrl,boolean hasImage,boolean showImage,boolean showText) {}
	record OrderedEntry(Entry entry,long order) {}
	record AlbumPage(List<Entry> items,String nextCursor) {}
	private record Metadata(String key,String type) {}
}
