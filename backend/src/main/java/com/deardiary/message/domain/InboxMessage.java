package com.deardiary.message.domain;

import java.time.OffsetDateTime;
import java.util.UUID;

public record InboxMessage(UUID id, String body, String senderDisplayName, boolean anonymous, OffsetDateTime createdAt,
	OffsetDateTime readAt) {
}
