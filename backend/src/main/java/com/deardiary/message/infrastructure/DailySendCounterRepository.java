package com.deardiary.message.infrastructure;

import com.deardiary.message.domain.DailySendCounter;
import com.deardiary.message.domain.DailySendCounterId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DailySendCounterRepository extends JpaRepository<DailySendCounter, DailySendCounterId> {}
