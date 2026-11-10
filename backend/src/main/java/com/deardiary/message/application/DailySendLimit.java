package com.deardiary.message.application;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import com.deardiary.message.domain.DailySendCounter;
import com.deardiary.message.domain.DailySendCounterId;
import com.deardiary.message.infrastructure.DailySendCounterRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DailySendLimit {
	private static final int LIMIT = 30;
	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
	private final DailySendCounterRepository counters;
	public DailySendLimit(DailySendCounterRepository counters) { this.counters = counters; }

	// The caller locks the sender account before incrementing to serialize concurrent sends.
	@Transactional(propagation = Propagation.MANDATORY)
	public void record(UUID senderId) {
		LocalDate date = LocalDate.now(SEOUL);
		var counter = counters.findById(new DailySendCounterId(senderId, date))
			.orElseGet(() -> new DailySendCounter(senderId, date));
		if (!counter.incrementIfAvailable(LIMIT)) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
		counters.saveAndFlush(counter);
	}
}
