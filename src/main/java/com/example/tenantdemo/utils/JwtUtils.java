package com.example.tenantdemo.utils;

import com.example.tenantdemo.dto.UserDO;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * JWT utility for generating and validating tokens.
 *
 * The access token embeds:
 *   - userId       (subject)
 *   - tenantCode   (which tenant this user belongs to)
 *   - userType     (e.g. ADMIN, USER)
 *   - email
 *
 * The tenantCode in the token allows services to look up the
 * correct database from TenantRegistry without an extra DB call.
 */
@Component
public class JwtUtils {

    private SecretKey jwtSecretKey;

    @Value("${jwt.secret}")
    public void setJwtSecret(String secret) {
        this.jwtSecretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    @Value("${jwt.access.expiration}")
    private long accessTokenExpiration;

    @Value("${jwt.refresh.expiration}")
    private long refreshTokenExpiration;

    // ──────────────────────────────────────────────────────────────
    //  Token generation
    // ──────────────────────────────────────────────────────────────

    /**
     * Generates an access token embedding tenantCode so every
     * authenticated request knows which tenant DB to use.
     */
    public String generateAccessToken(String email, String userId, String userType, String tenantCode) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("email", email);
        claims.put("userType", userType);
        claims.put("tenantCode", tenantCode);

        return Jwts.builder()
                .setClaims(claims)
                .setSubject(userId)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + accessTokenExpiration))
                .signWith(jwtSecretKey)
                .compact();
    }

    public String generateRefreshToken(String email) {
        return Jwts.builder()
                .setSubject(email)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + refreshTokenExpiration))
                .signWith(jwtSecretKey)
                .compact();
    }

    // ──────────────────────────────────────────────────────────────
    //  Token parsing
    // ──────────────────────────────────────────────────────────────

    public UserDO getUserDataFromToken(String token) {
        Claims claims = parseClaims(token);
        return UserDO.builder()
                .userId(Long.valueOf(claims.getSubject()))
                .email(claims.get("email", String.class))
                .userType(claims.get("userType", String.class))
                .tenantCode(claims.get("tenantCode", String.class))
                .build();
    }

    public boolean validateToken(String token) {
        try {
            parseClaims(token);
            return true;
        } catch (JwtException e) {
            return false;
        }
    }

    private Claims parseClaims(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(jwtSecretKey)
                .build()
                .parseClaimsJws(token)
                .getBody();
    }
}
