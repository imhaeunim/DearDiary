package com.deardiary.auth.domain;

public record SignUpCommand(String loginId, String password, String nickname, String phoneNumber, String publicId) {
	public SignUpCommand(String loginId, String password, String nickname, String phoneNumber) {
		this(loginId, password, nickname, phoneNumber, "diary" + java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 20));
	}
}
