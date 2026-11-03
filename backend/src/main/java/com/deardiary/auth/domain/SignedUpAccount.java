package com.deardiary.auth.domain;

import java.util.UUID;

public record SignedUpAccount(
	UUID id,
	String loginId,
	String nickname,
	String phoneNumber,
	String role
) {
}
