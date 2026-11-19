package com.deardiary.auth.domain;

public record SignUpCommand(String loginId, String password, String nickname, String phoneNumber, String publicId) {
	public SignUpCommand(String loginId, String password, String nickname, String phoneNumber) {
		this(loginId, password, nickname, phoneNumber, generatePublicId());
	}

	public static String generatePublicId() {
		String hex = java.util.UUID.randomUUID().toString().replace("-", "");
		StringBuilder result = new StringBuilder("diary");
		for (int i = 0; i < 20; i++) result.append((char) ('a' + Character.digit(hex.charAt(i), 16)));
		return result.toString();
	}
}
