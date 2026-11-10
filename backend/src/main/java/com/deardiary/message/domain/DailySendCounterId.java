package com.deardiary.message.domain;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

public class DailySendCounterId implements Serializable {
	private UUID senderId;
	private LocalDate counterDate;
	public DailySendCounterId() {}
	public DailySendCounterId(UUID senderId, LocalDate counterDate) { this.senderId = senderId; this.counterDate = counterDate; }
	@Override public boolean equals(Object other) {
		return other instanceof DailySendCounterId id && Objects.equals(senderId, id.senderId) && Objects.equals(counterDate, id.counterDate);
	}
	@Override public int hashCode() { return Objects.hash(senderId, counterDate); }
}
