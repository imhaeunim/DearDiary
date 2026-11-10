package com.deardiary.message.domain;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import jakarta.persistence.*;

@Entity
@IdClass(DailySendCounterId.class)
@Table(name = "daily_send_counters", schema = "app")
public class DailySendCounter {
	@Id @Column(name = "sender_id") private UUID senderId;
	@Id @Column(name = "counter_date") private LocalDate counterDate;
	@Column(name = "sent_count", nullable = false) private int sentCount;
	@Column(name = "updated_at", nullable = false) private OffsetDateTime updatedAt;
	protected DailySendCounter() {}
	public DailySendCounter(UUID senderId, LocalDate date) {
		this.senderId = senderId; this.counterDate = date; this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
	}
	public boolean incrementIfAvailable(int limit) {
		if (sentCount >= limit) return false;
		sentCount++;
		updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
		return true;
	}
}
