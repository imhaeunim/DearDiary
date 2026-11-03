package com.deardiary.phone.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class PhoneNormalizerTest {

	private final PhoneNormalizer normalizer = new PhoneNormalizer();

	@Test
	void normalizesAKoreanMobileNumber() {
		assertThat(normalizer.normalizeKoreanMobile("010-1234-5678"))
			.isEqualTo("+821012345678");
		assertThat(normalizer.normalizeKoreanMobile("+82 10 1234 5678"))
			.isEqualTo("+821012345678");
	}

	@Test
	void rejectsANonMobileNumber() {
		assertThatThrownBy(() -> normalizer.normalizeKoreanMobile("02-123-4567"))
			.isInstanceOf(IllegalArgumentException.class);
	}
}
