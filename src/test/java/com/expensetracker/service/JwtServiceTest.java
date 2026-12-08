package com.expensetracker.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.util.ReflectionTestUtils;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.MalformedJwtException;

class JwtServiceTest {

    private static final String HASH = "$2a$10$currentPasswordHash";

    private static UserDetails user(String email, String passwordHash) {
        return User.withUsername(email).password(passwordHash).authorities("ROLE_USER").build();
    }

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
        String token = jwtService.generateToken("user@example.com", HASH);

        assertThat(jwtService.extractEmail(token)).isEqualTo("user@example.com");
    }

    @Test
    void tokenIsValidForItsOwnEmail() {
        String token = jwtService.generateToken("user@example.com", HASH);

        assertThat(jwtService.isTokenValid(token, user("user@example.com", HASH))).isTrue();
    }

    @Test
    void tokenIsNotValidForAnotherEmail() {
        String token = jwtService.generateToken("user@example.com", HASH);

        assertThat(jwtService.isTokenValid(token, user("someone.else@example.com", HASH))).isFalse();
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
        String foreignToken = otherService.generateToken("user@example.com", HASH);

        assertThatThrownBy(() -> jwtService.extractEmail(foreignToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService expiringService = newJwtService(SECRET, -1_000L);
        String expired = expiringService.generateToken("user@example.com", HASH);

        assertThatThrownBy(() -> jwtService.extractEmail(expired))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    void tokenIsInvalidAfterThePasswordChanges() {
        String token = jwtService.generateToken("user@example.com", HASH);

        assertThat(jwtService.isTokenValid(token, user("user@example.com", "$2a$10$newPasswordHash")))
                .isFalse();
    }

    @Test
    void tokenWithoutCredentialsFingerprintIsInvalid() {
        // Shape of tokens issued before revocation support existed
        String legacy = Jwts.builder()
                .setSubject("user@example.com")
                .setExpiration(new java.util.Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes()), SignatureAlgorithm.HS256)
                .compact();

        assertThat(jwtService.isTokenValid(legacy, user("user@example.com", HASH))).isFalse();
    }

    @Test
    void tokenDoesNotExposeThePasswordHash() {
        String token = jwtService.generateToken("user@example.com", HASH);
        String payload = new String(java.util.Base64.getUrlDecoder().decode(token.split("\\.")[1]));

        assertThat(payload).doesNotContain(HASH);
    }
}
