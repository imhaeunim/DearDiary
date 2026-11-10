package com.deardiary.common.api;

public record ApiError(String code, String message) {
	public static ApiError forStatus(int status) {
		return switch (status) {
			case 400 -> new ApiError("BAD_REQUEST", "Invalid request");
			case 401 -> new ApiError("UNAUTHORIZED", "Authentication required or credentials invalid");
			case 403 -> new ApiError("FORBIDDEN", "Access denied");
			case 404 -> new ApiError("NOT_FOUND", "Resource not found");
			case 405 -> new ApiError("METHOD_NOT_ALLOWED", "Method not allowed");
			case 409 -> new ApiError("CONFLICT", "Request conflicts with existing data");
			case 429 -> new ApiError("TOO_MANY_REQUESTS", "Daily message limit reached");
			default -> status >= 500 ? new ApiError("INTERNAL_ERROR", "Internal server error")
				: new ApiError("REQUEST_ERROR", "Request could not be processed");
		};
	}
}
