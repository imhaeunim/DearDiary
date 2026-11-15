package com.deardiary.account.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import com.deardiary.account.application.CurrentAccountService;
import com.deardiary.account.application.AccountSettingsService;
import com.deardiary.account.domain.Account;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class AccountControllerTest {

	private final CurrentAccountService service = mock(CurrentAccountService.class);
	private final AccountController controller = new AccountController(service, mock(AccountSettingsService.class));

	@Test
	void returnsTheCurrentAccount() {
		UUID userId = UUID.randomUUID();
		when(service.findActiveAccount(userId))
			.thenReturn(Optional.of(new Account(userId, "민준", "USER", true)));

		var response = controller.getCurrentAccount(userId);

		assertThat(response.id()).isEqualTo(userId);
		assertThat(response.nickname()).isEqualTo("민준");
		assertThat(response.role()).isEqualTo("USER");
		assertThat(response.acceptsMessages()).isTrue();
	}

	@Test
	void rejectsAnAccountThatIsNoLongerActive() {
		UUID userId = UUID.randomUUID();
		when(service.findActiveAccount(userId)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> controller.getCurrentAccount(userId))
			.isInstanceOf(ResponseStatusException.class)
			.hasMessageContaining("401 UNAUTHORIZED");
	}
}
