package com.deardiary.phone.domain;

import java.util.UUID;

public record PhoneRecipient(UUID id, String status, boolean acceptsMessages, String verificationSource) {}
