package com.deardiary.phone.infrastructure;

import java.util.Optional;
import java.util.UUID;
import com.deardiary.phone.domain.PhoneBindingEntity;
import com.deardiary.phone.domain.PhoneRecipient;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PhoneBindingJpaRepository extends JpaRepository<PhoneBindingEntity, UUID> {
	@Query("""
		select new com.deardiary.phone.domain.PhoneRecipient(u.id, u.status, u.acceptsMessages, p.verificationSource)
		from PhoneBindingEntity p, UserEntity u
		where p.userId = u.id and p.phoneHmac = :hmac and p.revokedAt is null
		""")
	Optional<PhoneRecipient> findRecipientByHmac(@Param("hmac") byte[] hmac);
}
