package com.ngo.impact.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;

@Component
public class JwtTokenProvider {

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @Value("${app.jwt.expiration-ms}")
    private long jwtExpirationInMs;

    private Key getSigningKey() {
        byte[] keyBytes = jwtSecret.getBytes(StandardCharsets.UTF_8);
        return Keys.hmacShaKeyFor(keyBytes);
    }

    public String generateToken(Authentication authentication) {
        return generateToken((UserPrincipal) authentication.getPrincipal(), "STORE", jwtExpirationInMs);
    }

    public String generateAdminToken(UserPrincipal userPrincipal, long expirationMs) {
        return generateToken(userPrincipal, "ADMIN", expirationMs);
    }

    private String generateToken(UserPrincipal userPrincipal, String portal, long expirationMs) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + expirationMs);

        return Jwts.builder()
                .setSubject(Long.toString(userPrincipal.getId()))
                .claim("email", userPrincipal.getEmail())
                .claim("tv", userPrincipal.getTokenVersion())
                .claim("portal", portal)
                .setIssuedAt(now)
                .setExpiration(expiryDate)
                .signWith(getSigningKey(), SignatureAlgorithm.HS256)
                .compact();
    }

    public Long getUserIdFromJWT(String token) {
        return Long.parseLong(parseClaims(token).getSubject());
    }

    public Integer getTokenVersionFromJWT(String token) {
        Object tv = parseClaims(token).get("tv");
        return tv instanceof Number n ? n.intValue() : null;
    }

    public Date getExpirationFromJWT(String token) {
        return parseClaims(token).getExpiration();
    }

    public String getPortalFromJWT(String token) {
        Object portal = parseClaims(token).get("portal");
        return portal != null ? portal.toString() : null;
    }

    private Claims parseClaims(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(getSigningKey())
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    public boolean validateToken(String authToken) {
        try {
            Jwts.parserBuilder().setSigningKey(getSigningKey()).build().parseClaimsJws(authToken);
            return true;
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }
}
