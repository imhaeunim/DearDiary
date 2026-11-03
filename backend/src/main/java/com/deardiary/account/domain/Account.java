package com.deardiary.account.domain;

import java.util.UUID;

public record Account(UUID id, String nickname, String role, boolean acceptsMessages) {
}
