package com.deardiary.message.api;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import com.deardiary.message.application.MessageService;
import com.deardiary.message.domain.InboxMessage;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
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
		var result = service.send(userId, request.recipientPhone(), request.recipientPublicId(), request.body(), request.anonymous(), key);
		return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
			.body(new SentMessage(result.message().id(), result.message().createdAt(), result.message().anonymous()));
	}

	@GetMapping("/inbox")
	Inbox inbox(@AuthenticationPrincipal UUID userId, @RequestParam(required = false) String cursor) {
		OffsetDateTime before = null;
		UUID beforeId = null;
		if (cursor != null) {
			try {
				String decoded = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
				String[] parts = decoded.split("\\|", -1);
				if (parts.length != 2) throw new IllegalArgumentException();
				before = OffsetDateTime.parse(parts[0]);
				beforeId = UUID.fromString(parts[1]);
			} catch (RuntimeException exception) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cursor");
			}
		}
		List<InboxMessage> found = service.inbox(userId, before, beforeId, PAGE_SIZE + 1);
		boolean more = found.size() > PAGE_SIZE;
		List<InboxMessage> page = found.subList(0, Math.min(PAGE_SIZE, found.size()));
		String next = more ? encodeCursor(page.getLast()) : null;
		return new Inbox(page, next);
	}

	private String encodeCursor(InboxMessage message) {
		String value = message.createdAt() + "|" + message.id();
		return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
	}

	record SendRequest(String recipientPhone, String recipientPublicId, @NotBlank @Size(max = 1000) String body,
		@NotNull Boolean anonymous) {}
	record SentMessage(UUID id, OffsetDateTime createdAt, boolean anonymous) {}
	record Inbox(List<InboxMessage> items, String nextCursor) {}
}
