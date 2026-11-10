package com.deardiary.message.api;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import com.deardiary.message.application.MessageService;
import com.deardiary.message.domain.InboxMessage;
import com.deardiary.message.domain.SentMessageItem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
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
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/messages")
class MessageController {
	private static final int PAGE_SIZE = 20;
	private final MessageService service;
	MessageController(MessageService service) { this.service = service; }

	@PostMapping
	ResponseEntity<SentMessage> send(@AuthenticationPrincipal UUID userId,
		@RequestHeader(value = "Idempotency-Key", required = false) String key,
		@Valid @RequestBody SendRequest request) {
		var result = service.send(userId, request.recipientPhone(), request.recipientPublicId(), request.body(), request.anonymous(), request.senderName(), key);
		return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
			.body(new SentMessage(result.message().id(), result.message().createdAt(), result.message().anonymous()));
	}

	@PostMapping("/{messageId}/replies")
	ResponseEntity<SentMessage> reply(@AuthenticationPrincipal UUID userId, @PathVariable UUID messageId,
		@RequestHeader(value = "Idempotency-Key", required = false) String key, @Valid @RequestBody ReplyRequest request) {
		var result = service.reply(userId, messageId, request.body(), request.anonymous(), request.senderName(), key);
		return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
			.body(new SentMessage(result.message().id(), result.message().createdAt(), result.message().anonymous()));
	}

	@GetMapping("/{messageId}")
	com.deardiary.message.domain.MessageDetail detail(@AuthenticationPrincipal UUID userId, @PathVariable UUID messageId) {
		return service.detail(userId, messageId);
	}

	@PatchMapping("/{messageId}/read")
	com.deardiary.message.domain.MessageDetail markRead(@AuthenticationPrincipal UUID userId, @PathVariable UUID messageId) {
		return service.markRead(userId, messageId);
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
		return new Sent(page, next);
	}

	@GetMapping("/inbox")
	Inbox inbox(@AuthenticationPrincipal UUID userId, @RequestParam(required = false) String cursor) {
		Cursor before = decodeCursor(cursor);
		List<InboxMessage> found = service.inbox(userId, before.time(), before.id(), PAGE_SIZE + 1);
		boolean more = found.size() > PAGE_SIZE;
		List<InboxMessage> page = found.subList(0, Math.min(PAGE_SIZE, found.size()));
		String next = more ? encodeCursor(page.getLast().createdAt(), page.getLast().id()) : null;
		return new Inbox(page, next);
	}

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

	record SendRequest(String recipientPhone, String recipientPublicId, @NotBlank @Size(max = 1000) String body,
		@NotNull Boolean anonymous, String senderName) {}
	record ReplyRequest(@NotBlank @Size(max = 1000) String body, @NotNull Boolean anonymous, String senderName) {}
	record SentMessage(UUID id, OffsetDateTime createdAt, boolean anonymous) {}
	record Inbox(List<InboxMessage> items, String nextCursor) {}
	record Sent(List<SentMessageItem> items, String nextCursor) {}
	record Cursor(OffsetDateTime time, UUID id) {}
}
