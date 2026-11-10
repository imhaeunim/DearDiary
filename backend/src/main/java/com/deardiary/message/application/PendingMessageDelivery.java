package com.deardiary.message.application;

import java.util.UUID;
import com.deardiary.message.infrastructure.MessageRepository;
import com.deardiary.phone.application.PhoneAddressLock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PendingMessageDelivery {
	private final MessageRepository messages;
	private final PhoneAddressLock phoneLock;

	public PendingMessageDelivery(MessageRepository messages, PhoneAddressLock phoneLock) {
		this.messages = messages;
		this.phoneLock = phoneLock;
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void lockPhone(byte[] hmac) {
		phoneLock.lock(hmac);
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public void deliver(UUID userId, byte[] hmac) {
		messages.assignPending(userId, hmac);
	}
}
