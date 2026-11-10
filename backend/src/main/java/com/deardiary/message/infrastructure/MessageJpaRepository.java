package com.deardiary.message.infrastructure;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import com.deardiary.message.domain.InboxMessage;
import com.deardiary.message.domain.MessageEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MessageJpaRepository extends JpaRepository<MessageEntity, UUID> {
	Optional<MessageEntity> findBySenderIdAndIdempotencyKey(UUID senderId, String idempotencyKey);

	@Modifying(flushAutomatically = true)
	@Query("""
		update MessageEntity m set m.recipientId = :userId, m.pendingPhoneHmac = null
		where m.recipientId is null and m.pendingPhoneHmac = :hmac and m.senderId <> :userId
		""")
	int assignPending(@Param("userId") UUID userId, @Param("hmac") byte[] hmac);

	@Query("""
		select new com.deardiary.message.domain.InboxMessage(m.id, m.body,
		case when m.anonymous = true then '익명' else u.nickname end, m.anonymous, m.createdAt)
		from MessageEntity m, UserEntity u where m.senderId = u.id
		and m.recipientId = :userId and m.recipientDeletedAt is null
		order by m.createdAt desc, m.id desc
		""")
	List<InboxMessage> findInbox(@Param("userId") UUID userId, Pageable pageable);

	@Query("""
		select new com.deardiary.message.domain.InboxMessage(m.id, m.body,
		case when m.anonymous = true then '익명' else u.nickname end, m.anonymous, m.createdAt)
		from MessageEntity m, UserEntity u where m.senderId = u.id
		and m.recipientId = :userId and m.recipientDeletedAt is null
		and (m.createdAt < :before or (m.createdAt = :before and m.id < :beforeId))
		order by m.createdAt desc, m.id desc
		""")
	List<InboxMessage> findInboxBefore(@Param("userId") UUID userId, @Param("before") OffsetDateTime before,
		@Param("beforeId") UUID beforeId, Pageable pageable);
}
