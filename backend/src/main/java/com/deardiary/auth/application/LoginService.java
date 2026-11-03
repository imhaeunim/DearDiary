package com.deardiary.auth.application;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;

import com.deardiary.account.application.CurrentAccountService;
import com.deardiary.account.domain.Account;
import com.deardiary.auth.infrastructure.LoginRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LoginService {
	private static final String DUMMY_HASH = "$2a$10$7EqJtq98hPqEX7fNZaFWoO5JtF6GZyd98Z0RLQp9mo3y/Uh8YS4eW";
	private final LoginRepository credentials;
	private final CurrentAccountService accounts;
	private final PasswordEncoder passwordEncoder;

	public LoginService(LoginRepository credentials, CurrentAccountService accounts, PasswordEncoder passwordEncoder) {
		this.credentials = credentials;
		this.accounts = accounts;
		this.passwordEncoder = passwordEncoder;
	}

	@Transactional(readOnly = true)
	public Optional<Account> authenticate(String loginId, String password) {
		if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
			return Optional.empty();
		}
		var credential = credentials.findByLoginId(loginId.trim().toLowerCase(Locale.ROOT));
		String hash = credential.map(c -> c.passwordHash()).orElse(DUMMY_HASH);
		if (!passwordEncoder.matches(password, hash) || credential.isEmpty()) {
			return Optional.empty();
		}
		return accounts.findActiveAccount(credential.get().userId());
	}
}
