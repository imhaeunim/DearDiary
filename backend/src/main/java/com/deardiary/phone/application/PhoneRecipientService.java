package com.deardiary.phone.application;

import java.util.Optional;
import com.deardiary.phone.domain.PhoneRecipient;
import com.deardiary.phone.infrastructure.PhoneBindingJpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PhoneRecipientService {
	private final PhoneBindingJpaRepository phones;
	public PhoneRecipientService(PhoneBindingJpaRepository phones) { this.phones = phones; }

	@Transactional(readOnly = true)
	public Optional<PhoneRecipient> findRecipient(byte[] hmac) {
		return phones.findRecipientByHmac(hmac);
	}
}
