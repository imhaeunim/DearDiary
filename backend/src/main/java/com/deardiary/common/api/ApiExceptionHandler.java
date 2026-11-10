package com.deardiary.common.api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
	private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

	@ExceptionHandler(Exception.class)
	ResponseEntity<ApiError> handle(Exception exception) {
		HttpStatusCode status;
		if (exception instanceof ErrorResponse error) {
			status = error.getStatusCode();
		} else {
			ResponseStatus annotation = AnnotatedElementUtils.findMergedAnnotation(exception.getClass(), ResponseStatus.class);
			status = annotation == null ? HttpStatus.INTERNAL_SERVER_ERROR : annotation.code();
		}
		if (status.is5xxServerError()) log.error("Unhandled request failure", exception);
		return ResponseEntity.status(status).body(ApiError.forStatus(status.value()));
	}
}
