package com.deardiary.account.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import com.deardiary.account.domain.Account;
import com.deardiary.account.infrastructure.AccountRepository;

import org.junit.jupiter.api.Test;

class CurrentAccountServiceTest {

	private final AccountRepository accounts = mock(AccountRepository.class);
	private final CurrentAccountService service = new CurrentAccountService(accounts);

	@Test
	void returnsAnActiveAccount() {
		UUID userId = UUID.randomUUID();
		Account account = new Account(userId, "민준", "USER", true);
		when(accounts.findActiveById(userId)).thenReturn(Optional.of(account));

		assertThat(service.findActiveAccount(userId)).contains(account);
		verify(accounts).findActiveById(userId);
	}

	@Test
	void doesNotReturnAnInactiveOrMissingAccount() {
		UUID userId = UUID.randomUUID();
		when(accounts.findActiveById(userId)).thenReturn(Optional.empty());

		assertThat(service.findActiveAccount(userId)).isEmpty();
	}
}
