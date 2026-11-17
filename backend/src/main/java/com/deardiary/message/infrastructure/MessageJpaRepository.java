package com.deardiary.message.infrastructure;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import com.deardiary.message.domain.InboxMessage;
import com.deardiary.message.domain.MessageEntity;
import com.deardiary.message.domain.SentMessageItem;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MessageJpaRepository extends JpaRepository<MessageEntity, UUID> {
	Optional<MessageEntity> findBySenderIdAndIdempotencyKey(UUID senderId, String idempotencyKey);
	Optional<MessageEntity> findByIdAndRecipientIdAndRecipientDeletedAtIsNull(UUID id, UUID recipientId);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("""
		update MessageEntity m set
		m.senderDeletedAt = case when m.senderId = :userId then coalesce(m.senderDeletedAt, :deletedAt) else m.senderDeletedAt end,
		m.recipientDeletedAt = case when m.recipientId = :userId then coalesce(m.recipientDeletedAt, :deletedAt) else m.recipientDeletedAt end
		where m.id = :id and (m.senderId = :userId or m.recipientId = :userId)
		""")
	int deleteForUser(@Param("id") UUID id, @Param("userId") UUID userId, @Param("deletedAt") OffsetDateTime deletedAt);

	@Query("""
		select new com.deardiary.message.domain.SentMessageItem(m.id, m.body, m.senderDisplayName, m.anonymous, m.createdAt)
		from MessageEntity m where m.senderId = :userId and m.senderDeletedAt is null
		order by m.createdAt desc, m.id desc
		""")
	List<SentMessageItem> findSent(@Param("userId") UUID userId, Pageable pageable);

	@Query("""
		select new com.deardiary.message.domain.SentMessageItem(m.id, m.body, m.senderDisplayName, m.anonymous, m.createdAt)
		from MessageEntity m where m.senderId = :userId and m.senderDeletedAt is null
		and (m.createdAt < :before or (m.createdAt = :before and m.id < :beforeId))
		order by m.createdAt desc, m.id desc
		""")
	List<SentMessageItem> findSentBefore(@Param("userId") UUID userId, @Param("before") OffsetDateTime before,
		@Param("beforeId") UUID beforeId, Pageable pageable);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("""
		update MessageEntity m set m.readAt = :readAt
		where m.id = :id and m.recipientId = :userId and m.recipientDeletedAt is null and m.readAt is null
		""")
	int markRead(@Param("id") UUID id, @Param("userId") UUID userId, @Param("readAt") OffsetDateTime readAt);

	@Query("""
		select new com.deardiary.message.domain.MessageDetail(m.id, m.body,
		case when m.anonymous = true or u.id is null then m.senderDisplayName else u.nickname end,
		m.anonymous, m.createdAt, m.readAt,
		case when m.anonymous = false and u.status = 'ACTIVE' then u.publicId else null end)
		from MessageEntity m left join UserEntity u on m.senderId = u.id
		where m.id = :id and m.recipientId = :userId and m.recipientDeletedAt is null
		""")
	Optional<com.deardiary.message.domain.MessageDetail> findDetail(@Param("id") UUID id, @Param("userId") UUID userId);

	@Modifying(flushAutomatically = true)
	@Query("""
		update MessageEntity m set m.recipientId = :userId, m.pendingPhoneHmac = null
		where m.recipientId is null and m.pendingPhoneHmac = :hmac and m.senderId <> :userId
		""")
	int assignPending(@Param("userId") UUID userId, @Param("hmac") byte[] hmac);

	@Query("""
		select new com.deardiary.message.domain.InboxMessage(m.id, m.body,
		case when m.anonymous = true or u.id is null then m.senderDisplayName else u.nickname end, m.anonymous, m.createdAt, m.readAt)
		from MessageEntity m left join UserEntity u on m.senderId = u.id
		where m.recipientId = :userId and m.recipientDeletedAt is null
		order by m.createdAt desc, m.id desc
		""")
	List<InboxMessage> findInbox(@Param("userId") UUID userId, Pageable pageable);

	@Query("""
		select new com.deardiary.message.domain.InboxMessage(m.id, m.body,
		case when m.anonymous = true or u.id is null then m.senderDisplayName else u.nickname end, m.anonymous, m.createdAt, m.readAt)
		from MessageEntity m left join UserEntity u on m.senderId = u.id
		where m.recipientId = :userId and m.recipientDeletedAt is null
		and (m.createdAt < :before or (m.createdAt = :before and m.id < :beforeId))
		order by m.createdAt desc, m.id desc
		""")
	List<InboxMessage> findInboxBefore(@Param("userId") UUID userId, @Param("before") OffsetDateTime before,
		@Param("beforeId") UUID beforeId, Pageable pageable);
}
