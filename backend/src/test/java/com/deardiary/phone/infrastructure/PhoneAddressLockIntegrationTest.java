package com.deardiary.phone.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import com.deardiary.phone.application.PhoneAddressLock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class PhoneAddressLockIntegrationTest {
	@Autowired private PhoneAddressLock phoneLock;
	@Autowired private PlatformTransactionManager transactionManager;

	@Test
	void samePhoneWaitsUntilTheFirstTransactionEnds() throws Exception {
		var executor = Executors.newFixedThreadPool(2);
		var firstAcquired = new CountDownLatch(1);
		var releaseFirst = new CountDownLatch(1);
		var secondStarted = new CountDownLatch(1);
		byte[] hmac = new byte[32];
		hmac[0] = 42;
		try {
			var first = executor.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
				phoneLock.lock(hmac);
				firstAcquired.countDown();
				try {
					if (!releaseFirst.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Lock test timed out");
				} catch (InterruptedException exception) {
					Thread.currentThread().interrupt();
					throw new IllegalStateException(exception);
				}
				return null;
			}));
			assertThat(firstAcquired.await(10, TimeUnit.SECONDS)).isTrue();
			var second = executor.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
				secondStarted.countDown();
				phoneLock.lock(hmac);
				return true;
			}));
			assertThat(secondStarted.await(10, TimeUnit.SECONDS)).isTrue();
			assertThatThrownBy(() -> second.get(500, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
			releaseFirst.countDown();
			first.get(10, TimeUnit.SECONDS);
			assertThat(second.get(10, TimeUnit.SECONDS)).isTrue();
		} finally {
			releaseFirst.countDown();
			executor.shutdownNow();
		}
	}
}
