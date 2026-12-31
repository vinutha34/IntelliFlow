package com.intelliflow.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Date;

/**
 * Creates and verifies JSON Web Tokens (JWT).
 *
 * A JWT is a signed string the frontend sends back on every request as
 * "Authorization: Bearer <token>". The signature uses a secret that only
 * the backend knows (JWT_SECRET environment variable), so a user cannot
 * forge a token for someone else's email.
 */
@Service
public class JwtService {

    private final SecretKey signingKey;
    private final long expirationMs;

    public JwtService(@Value("${app.jwt-secret}") String secret,
                      @Value("${app.jwt-expiration-ms:86400000}") long expirationMs) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET must be set (see .env.example)");
        }
        // HS256 needs a key of at least 256 bits. Hashing the configured
        // secret with SHA-256 always gives exactly 256 bits, even if the
        // person deploying chose a shorter passphrase. Use a long random
        // secret in production anyway.
        try {
            byte[] keyBytes = MessageDigest.getInstance("SHA-256")
                    .digest(secret.getBytes(StandardCharsets.UTF_8));
            this.signingKey = Keys.hmacShaKeyFor(keyBytes);
        } catch (Exception e) {
            throw new IllegalStateException("Could not build JWT signing key", e);
        }
        this.expirationMs = expirationMs;
    }

    /** Issue a token whose subject ("sub") is the user's email. */
    public String generateToken(String email) {
        Date now = new Date();
        return Jwts.builder()
                .subject(email)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expirationMs))
                .signWith(signingKey)
                .compact();
    }

    /**
     * Verify signature + expiry and return the email inside the token.
     * Throws a JwtException if the token is invalid or expired.
     */
    public String extractEmail(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return claims.getSubject();
    }
}
