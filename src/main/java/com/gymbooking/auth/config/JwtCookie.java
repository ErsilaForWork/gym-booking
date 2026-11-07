package com.gymbooking.auth.config;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@RequiredArgsConstructor
public class JwtCookie {
    static final String NAME = "jwt_token";
    static final String ISSUER = "gym-booking";
    private static final Duration TTL = Duration.ofDays(1);
    private final JwtEncoder encoder;
    private final JwtDecoder decoder;
    private final boolean secure;
    private final Clock clock;

    public ResponseCookie issue(long userId) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(ISSUER).subject(Long.toString(userId))
                .issuedAt(now).expiresAt(now.plus(TTL)).build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return cookie(token, TTL);
    }

    public ResponseCookie clear() {
        return cookie("", Duration.ZERO);
    }

    Optional<Long> userId(String raw) {
        try {
            long userId = Long.parseLong(decoder.decode(raw).getSubject());
            return userId > 0 ? Optional.of(userId) : Optional.empty();
        } catch (JwtException | IllegalArgumentException failure) {
            return Optional.empty();
        }
    }

    private ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from(NAME, value).path("/").httpOnly(true).secure(secure)
                .sameSite("Lax").maxAge(maxAge).build();
    }
}
