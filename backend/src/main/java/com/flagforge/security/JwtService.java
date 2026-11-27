package com.flagforge.security;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    private final SecretKey key;
    private final long accessMinutes;
    public JwtService(@Value("${flagforge.jwt.secret}") String secret,@Value("${flagforge.jwt.access-minutes}") long accessMinutes){
        this.key=Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));this.accessMinutes=accessMinutes;
    }
    public String create(UUID userId,String email){
        Instant now=Instant.now();
        return Jwts.builder().subject(userId.toString()).claim("email",email).issuedAt(Date.from(now)).expiration(Date.from(now.plusSeconds(accessMinutes*60))).signWith(key).compact();
    }
    public UUID subject(String token){
        return UUID.fromString(Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload().getSubject());
    }
}
