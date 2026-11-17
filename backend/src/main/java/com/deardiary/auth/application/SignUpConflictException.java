package com.deardiary.auth.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
class SignUpConflictException extends RuntimeException {

	SignUpConflictException() {
		super("The login ID, public ID, or phone number is already in use");
	}
}
