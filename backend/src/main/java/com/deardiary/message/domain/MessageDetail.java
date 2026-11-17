package com.deardiary.message.domain;

import java.time.OffsetDateTime;
import java.util.UUID;

public record MessageDetail(UUID id, String body, String senderDisplayName, boolean anonymous,
	OffsetDateTime createdAt, OffsetDateTime readAt, String senderPublicId) {}
