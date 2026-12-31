package com.intelliflow.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    private final JwtService jwt = new JwtService("test-secret-for-unit-tests-only-1234567890", 60_000);

    @Test
    void generatedTokenRoundTripsEmail() {
        String token = jwt.generateToken("vinutha@example.com");
        assertEquals(3, token.split("\\.").length); // header.payload.signature
        assertEquals("vinutha@example.com", jwt.extractEmail(token));
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = jwt.generateToken("vinutha@example.com");
        String tampered = token.substring(0, token.length() - 2) + "xx";
        assertThrows(Exception.class, () -> jwt.extractEmail(tampered));
    }

    @Test
    void tokenSignedWithDifferentSecretIsRejected() {
        JwtService other = new JwtService("a-completely-different-secret-0987654321", 60_000);
        String token = other.generateToken("vinutha@example.com");
        assertThrows(Exception.class, () -> jwt.extractEmail(token));
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService shortLived = new JwtService("test-secret-for-unit-tests-only-1234567890", -1_000);
        String token = shortLived.generateToken("vinutha@example.com");
        assertThrows(Exception.class, () -> jwt.extractEmail(token));
    }
}
