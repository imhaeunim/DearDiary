package com.deardiary.account.domain;

import java.util.UUID;

public record Account(UUID id, String nickname, String role, boolean acceptsMessages, String publicId) {
	public Account(UUID id, String nickname, String role, boolean acceptsMessages) {
		this(id, nickname, role, acceptsMessages, null);
	}
}
