package com.expensetracker.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Date;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;

@Service
public class JwtService {

    // Claim tying a token to the password it was issued under
    static final String CREDENTIALS_CLAIM = "cfp";

    @Value("${jwt.secret}")
    private String secretKey;

    @Value("${jwt.expiration}")
    private Long jwtExpiration;

    private Key getSignInKey(){
        return Keys.hmacShaKeyFor(secretKey.getBytes());
    }

    /**
     * Issues a token for the user. The token carries a keyed fingerprint of the
     * stored password hash, so changing the password revokes every token issued
     * before the change.
     */
    public String generateToken(String email, String passwordHash){

        return Jwts.builder()
                    .setSubject(email)
                    .claim(CREDENTIALS_CLAIM, credentialsFingerprint(passwordHash))
                    .setIssuedAt(new Date())
                    .setExpiration(new Date(System.currentTimeMillis()+jwtExpiration))
                    .signWith(getSignInKey(), SignatureAlgorithm.HS256).compact();
    }

    public String extractEmail(String token){
        return parseClaims(token).getSubject();
    }

    /**
     * Valid when the token belongs to this user, has not expired, and was issued
     * under the user's current password.
     */
    public boolean isTokenValid(String token, UserDetails user){

        Claims claims = parseClaims(token);   // rejects bad signatures and expired tokens
        String fingerprint = claims.get(CREDENTIALS_CLAIM, String.class);

        return claims.getSubject().equals(user.getUsername())
                && claims.getExpiration().after(new Date())
                && fingerprint != null
                && MessageDigest.isEqual(
                        fingerprint.getBytes(StandardCharsets.UTF_8),
                        credentialsFingerprint(user.getPassword()).getBytes(StandardCharsets.UTF_8));
    }

    private Claims parseClaims(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(getSignInKey())
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    // HMAC of the password hash under the JWT secret: reveals nothing about the password
    private String credentialsFingerprint(String passwordHash) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(passwordHash.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HmacSHA256 is not available", ex);
        }
    }
}
