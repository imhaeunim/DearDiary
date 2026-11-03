package com.deardiary.phone.application;

public record ProtectedPhone(byte[] hmac, byte[] ciphertext, short keyVersion) {
}
