package com.deardiary.message.api;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import com.deardiary.message.application.MessageService;
import com.deardiary.message.image.MessageImageService;
import com.deardiary.message.domain.InboxMessage;
import com.deardiary.message.domain.SentMessageItem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Null;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/messages")
class MessageController {
	private static final int PAGE_SIZE = 20;
	private final MessageService service;
	private final MessageImageService images;
	MessageController(MessageService service, MessageImageService images) { this.service = service; this.images = images; }

	@PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
	ResponseEntity<SentMessage> send(@AuthenticationPrincipal UUID userId,
		@RequestHeader(value = "Idempotency-Key", required = false) String key,
		@Valid @RequestBody SendRequest request) {
		var result = service.send(userId, request.recipientPhone(), request.recipientPublicId(), request.body(), request.anonymous(), request.senderName(), key);
		return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
			.body(new SentMessage(result.message().id(), result.message().createdAt(), result.message().anonymous(), imageUrl(result.message().id())));
	}

	@PostMapping(path = "/public", consumes = MediaType.APPLICATION_JSON_VALUE)
	ResponseEntity<SentMessage> sendAsGuest(
		@RequestHeader(value = "Idempotency-Key", required = false) String key,
		@Valid @RequestBody GuestSendRequest request) {
		var result = service.sendAsGuest(request.recipientPublicId(), request.body(), request.senderName(), request.anonymous(), key);
		return ResponseEntity.status(HttpStatus.CREATED)
			.body(new SentMessage(result.message().id(), result.message().createdAt(), result.message().anonymous(), null));
	}

	@PostMapping(path = "/public", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	ResponseEntity<SentMessage> sendGuestImage(
		@RequestHeader(value = "Idempotency-Key", required = false) String key,
		@RequestParam String recipientPublicId, @RequestParam String body,
		@RequestParam String senderName, @RequestParam Boolean anonymous, @RequestParam MultipartFile image) throws IOException {
		validateImageRequest(body, recipientPublicId, image);
		var result = images.sendGuest(recipientPublicId, body, senderName, anonymous, key, image.getBytes());
		return ResponseEntity.status(HttpStatus.CREATED)
			.body(new SentMessage(result.message().id(), result.message().createdAt(), result.message().anonymous(), imageUrl(result.message().id())));
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	ResponseEntity<SentMessage> sendImage(@AuthenticationPrincipal UUID userId,
		@RequestHeader(value = "Idempotency-Key", required = false) String key,
		@RequestParam String recipientPublicId, @RequestParam String body, @RequestParam Boolean anonymous,
		@RequestParam(required = false) String senderName, @RequestParam MultipartFile image) throws IOException {
		validateImageRequest(body, recipientPublicId, image);
		var result = images.send(userId, recipientPublicId, body, anonymous, senderName, key, image.getBytes());
		return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
			.body(new SentMessage(result.message().id(), result.message().createdAt(), result.message().anonymous(), imageUrl(result.message().id())));
	}

	private void validateImageRequest(String body, String recipient, MultipartFile image) {
		if (body == null || body.isBlank() || body.length() > 1000 || recipient == null || recipient.isBlank()
			|| image.isEmpty() || image.getSize() > 5L * 1024 * 1024)
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid image message");
	}

	@GetMapping("/{messageId}")
	DetailView detail(@AuthenticationPrincipal UUID userId, @PathVariable UUID messageId) {
		return view(service.detail(userId, messageId));
	}

	@PatchMapping("/{messageId}/read")
	DetailView markRead(@AuthenticationPrincipal UUID userId, @PathVariable UUID messageId) {
		return view(service.markRead(userId, messageId));
	}

	@GetMapping("/{messageId}/image")
	ResponseEntity<byte[]> image(@AuthenticationPrincipal UUID userId, @PathVariable UUID messageId) {
		var file = images.privateImage(userId, messageId);
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType(file.contentType()))
			.header("X-Content-Type-Options", "nosniff").body(file.bytes());
	}

	@DeleteMapping("/{messageId}")
	ResponseEntity<Void> delete(@AuthenticationPrincipal UUID userId, @PathVariable UUID messageId) {
		service.delete(userId, messageId);
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/sent")
	Sent sent(@AuthenticationPrincipal UUID userId, @RequestParam(required = false) String cursor) {
		Cursor before = decodeCursor(cursor);
		List<SentMessageItem> found = service.sent(userId, before.time(), before.id(), PAGE_SIZE + 1);
		boolean more = found.size() > PAGE_SIZE;
		List<SentMessageItem> page = found.subList(0, Math.min(PAGE_SIZE, found.size()));
		String next = more ? encodeCursor(page.getLast().createdAt(), page.getLast().id()) : null;
		var imageIds = images.imageIds(page.stream().map(SentMessageItem::id).toList());
		return new Sent(page.stream().map(m -> new SentView(m.id(),m.body(),m.senderDisplayName(),m.anonymous(),m.createdAt(), imageIds.contains(m.id()) ? imagePath(m.id()) : null)).toList(), next);
	}

	@GetMapping("/inbox")
	Inbox inbox(@AuthenticationPrincipal UUID userId, @RequestParam(required = false) String cursor) {
		Cursor before = decodeCursor(cursor);
		List<InboxMessage> found = service.inbox(userId, before.time(), before.id(), PAGE_SIZE + 1);
		boolean more = found.size() > PAGE_SIZE;
		List<InboxMessage> page = found.subList(0, Math.min(PAGE_SIZE, found.size()));
		String next = more ? encodeCursor(page.getLast().createdAt(), page.getLast().id()) : null;
		var imageIds = images.imageIds(page.stream().map(InboxMessage::id).toList());
		return new Inbox(page.stream().map(m -> new MessageView(m.id(),m.body(),m.senderDisplayName(),m.anonymous(),m.createdAt(),m.readAt(),imageIds.contains(m.id()) ? imagePath(m.id()) : null)).toList(), next);
	}

	private DetailView view(com.deardiary.message.domain.MessageDetail m) {
		return new DetailView(m.id(),m.body(),m.senderDisplayName(),m.anonymous(),m.createdAt(),m.readAt(),imageUrl(m.id()),m.senderPublicId());
	}
	private String imageUrl(UUID id) { return images.hasImage(id) ? imagePath(id) : null; }
	private String imagePath(UUID id) { return "/api/messages/" + id + "/image"; }

	private Cursor decodeCursor(String cursor) {
		if (cursor != null) {
			try {
				String decoded = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
				String[] parts = decoded.split("\\|", -1);
				if (parts.length != 2) throw new IllegalArgumentException();
				return new Cursor(OffsetDateTime.parse(parts[0]), UUID.fromString(parts[1]));
			} catch (RuntimeException exception) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cursor");
			}
		}
		return new Cursor(null, null);
	}

	private String encodeCursor(OffsetDateTime createdAt, UUID id) {
		String value = createdAt + "|" + id;
		return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
	}

	record SendRequest(@Null String recipientPhone, @NotBlank String recipientPublicId, @NotBlank @Size(max = 1000) String body,
		@NotNull Boolean anonymous, String senderName) {}
	record GuestSendRequest(@NotBlank String recipientPublicId, @NotBlank @Size(max = 1000) String body,
		@NotBlank @Size(max = 30) String senderName, @NotNull Boolean anonymous) {}
	record SentMessage(UUID id, OffsetDateTime createdAt, boolean anonymous, String imageUrl) {}
	record MessageView(UUID id, String body, String senderDisplayName, boolean anonymous, OffsetDateTime createdAt, OffsetDateTime readAt, String imageUrl) {}
	record DetailView(UUID id, String body, String senderDisplayName, boolean anonymous, OffsetDateTime createdAt, OffsetDateTime readAt, String imageUrl, String senderPublicId) {}
	record SentView(UUID id, String body, String senderDisplayName, boolean anonymous, OffsetDateTime createdAt, String imageUrl) {}
	record Inbox(List<MessageView> items, String nextCursor) {}
	record Sent(List<SentView> items, String nextCursor) {}
	record Cursor(OffsetDateTime time, UUID id) {}
}
