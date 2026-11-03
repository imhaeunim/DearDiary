package com.deardiary.phone.application;

import org.springframework.stereotype.Component;

@Component
public class PhoneNormalizer {

	public String normalizeKoreanMobile(String input) {
		String compact = input.replaceAll("[\\s-]", "");
		if (compact.matches("010\\d{8}")) {
			return "+82" + compact.substring(1);
		}
		if (compact.matches("\\+8210\\d{8}")) {
			return compact;
		}
		throw new IllegalArgumentException("phoneNumber must be a Korean mobile number");
	}
}
