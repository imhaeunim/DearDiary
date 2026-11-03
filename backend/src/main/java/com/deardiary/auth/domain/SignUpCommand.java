package com.deardiary.auth.domain;

public record SignUpCommand(String loginId, String password, String nickname, String phoneNumber) {
}
