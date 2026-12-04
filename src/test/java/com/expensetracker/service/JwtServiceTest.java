package com.expensetracker.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.MalformedJwtException;

class JwtServiceTest {

    private static final String SECRET = "TestSecretKeyThatIsDefinitelyLongEnoughForHs256Signing!!";

    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = newJwtService(SECRET, 60_000L);
    }

    static JwtService newJwtService(String secret, long expirationMillis) {
        JwtService service = new JwtService();
        ReflectionTestUtils.setField(service, "secretKey", secret);
        ReflectionTestUtils.setField(service, "jwtExpiration", expirationMillis);
        return service;
    }

    @Test
    void generatedTokenContainsTheEmail() {
        String token = jwtService.generateToken("user@example.com");

        assertThat(jwtService.extractEmail(token)).isEqualTo("user@example.com");
    }

    @Test
    void tokenIsValidForItsOwnEmail() {
        String token = jwtService.generateToken("user@example.com");

        assertThat(jwtService.isTokenValid(token, "user@example.com")).isTrue();
    }

    @Test
    void tokenIsNotValidForAnotherEmail() {
        String token = jwtService.generateToken("user@example.com");

        assertThat(jwtService.isTokenValid(token, "someone.else@example.com")).isFalse();
    }

    @Test
    void malformedTokenIsRejected() {
        assertThatThrownBy(() -> jwtService.extractEmail("not-a-jwt"))
                .isInstanceOf(MalformedJwtException.class);
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        JwtService otherService = newJwtService(
                "AnotherSecretKeyThatIsAlsoLongEnoughForHs256Signing!!", 60_000L);
        String foreignToken = otherService.generateToken("user@example.com");

        assertThatThrownBy(() -> jwtService.extractEmail(foreignToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService expiringService = newJwtService(SECRET, -1_000L);
        String expired = expiringService.generateToken("user@example.com");

        assertThatThrownBy(() -> jwtService.extractEmail(expired))
                .isInstanceOf(ExpiredJwtException.class);
    }
}
