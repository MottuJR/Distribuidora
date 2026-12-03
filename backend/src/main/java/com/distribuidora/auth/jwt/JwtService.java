package com.distribuidora.auth.jwt;

import com.distribuidora.core.usuario.Usuario;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

@Component
public class JwtService {

    private final SecretKey key;
    private final long expirationMinutes;

    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiration-minutes}") long expirationMinutes) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMinutes = expirationMinutes;
    }

    public String generarToken(Usuario usuario) {
        Instant ahora = Instant.now();

        return Jwts.builder()
                .subject(usuario.getEmail())
                .claim("rol", usuario.getRol().name())
                .claim("nombre", usuario.getNombre())
                .issuedAt(Date.from(ahora))
                .expiration(Date.from(ahora.plusSeconds(expirationMinutes * 60)))
                .signWith(key)
                .compact();
    }

    /**
     * Sesión que se renueva sola: si al token le queda menos de la mitad de su vida, devuelve uno nuevo
     * con los mismos datos (el frontend lo guarda). Así, mientras se use, nunca vence. Null si no hace falta.
     */
    public String renovarSiHaceFalta(String token) {
        Claims claims = parseClaims(token);
        long restanteMs = claims.getExpiration().getTime() - System.currentTimeMillis();
        if (restanteMs > expirationMinutes * 60_000 / 2) {
            return null;
        }
        Instant ahora = Instant.now();
        return Jwts.builder()
                .subject(claims.getSubject())
                .claim("rol", claims.get("rol"))
                .claim("nombre", claims.get("nombre"))
                .issuedAt(Date.from(ahora))
                .expiration(Date.from(ahora.plusSeconds(expirationMinutes * 60)))
                .signWith(key)
                .compact();
    }

    public String extraerEmail(String token) {
        return parseClaims(token).getSubject();
    }

    public boolean esTokenValido(String token, String email) {
        try {
            Claims claims = parseClaims(token);
            return claims.getSubject().equals(email) && claims.getExpiration().after(new Date());
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
