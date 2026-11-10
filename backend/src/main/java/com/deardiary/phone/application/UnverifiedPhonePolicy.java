package com.deardiary.phone.application;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class UnverifiedPhonePolicy {
	private final Environment environment;

	public UnverifiedPhonePolicy(Environment environment) {
		this.environment = environment;
	}

	public boolean allowForLocalTesting() {
		String[] profiles = environment.getActiveProfiles();
		return profiles.length == 1 && "local".equals(profiles[0]);
	}
}
