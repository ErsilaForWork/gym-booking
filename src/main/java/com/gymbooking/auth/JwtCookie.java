package com.gymbooking.auth;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

@Component
class JwtCookie {
    static final String NAME = "jwt_token";
    private static final Duration TTL = Duration.ofDays(1);
    private static final String ISSUER = "gym-booking";
    private final MACSigner signer;
    private final MACVerifier verifier;
    private final boolean secure;
    private final Clock clock;

    JwtCookie(@Value("${app.jwt-secret}") String secret, @Value("${app.cookie-secure}") boolean secure,
              Clock clock) throws JOSEException {
        byte[] key = secret.getBytes(StandardCharsets.UTF_8);
        if (key.length < 32) {
            throw new IllegalArgumentException("APP_JWT_SECRET must contain at least 32 UTF-8 bytes.");
        }
        this.signer = new MACSigner(key);
        this.verifier = new MACVerifier(key);
        this.secure = secure;
        this.clock = clock;
    }

    ResponseCookie issue(long userId) {
        Instant now = clock.instant();
        JWTClaimsSet claims = new JWTClaimsSet.Builder().issuer(ISSUER).subject(Long.toString(userId))
                .issueTime(Date.from(now)).expirationTime(Date.from(now.plus(TTL))).build();
        SignedJWT token = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        try {
            token.sign(signer);
        } catch (JOSEException failure) {
            throw new IllegalStateException("JWT signing failed.", failure);
        }
        return cookie(token.serialize(), TTL);
    }

    ResponseCookie clear() {
        return cookie("", Duration.ZERO);
    }

    Optional<Long> userId(String raw) {
        try {
            SignedJWT token = SignedJWT.parse(raw);
            if (!JWSAlgorithm.HS256.equals(token.getHeader().getAlgorithm()) || !token.verify(verifier)) {
                return Optional.empty();
            }
            JWTClaimsSet claims = token.getJWTClaimsSet();
            Date expiry = claims.getExpirationTime();
            if (!ISSUER.equals(claims.getIssuer()) || expiry == null || !expiry.toInstant().isAfter(clock.instant())) {
                return Optional.empty();
            }
            long userId = Long.parseLong(claims.getSubject());
            return userId > 0 ? Optional.of(userId) : Optional.empty();
        } catch (ParseException | JOSEException | IllegalArgumentException failure) {
            return Optional.empty();
        }
    }

    private ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from(NAME, value).path("/").httpOnly(true).secure(secure)
                .sameSite("Lax").maxAge(maxAge).build();
    }
}
