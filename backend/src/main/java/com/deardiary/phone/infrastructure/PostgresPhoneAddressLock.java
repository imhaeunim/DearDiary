package com.deardiary.phone.infrastructure;

import java.nio.ByteBuffer;
import com.deardiary.phone.application.PhoneAddressLock;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PostgresPhoneAddressLock implements PhoneAddressLock {
	private final EntityManager entityManager;

	public PostgresPhoneAddressLock(EntityManager entityManager) {
		this.entityManager = entityManager;
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void lock(byte[] phoneHmac) {
		long key = ByteBuffer.wrap(phoneHmac).getLong();
		entityManager.createNativeQuery("select 1 from (select pg_advisory_xact_lock(:key)) as acquired")
			.setParameter("key", key).getSingleResult();
	}
}
