package com.example.shop.user.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.example.shop.user.events.AccountEmailEvent;
import com.example.shop.user.model.EmailPurpose;
import com.example.shop.user.model.EmailToken;
import com.example.shop.user.model.User;
import com.example.shop.user.repository.EmailTokenRepository;

/** Links that prove a user can read the mail sent to their address. Each one works once. */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class EmailTokenService {

    /** Keeps the shop from being used to flood someone's inbox. */
    static final Duration PAUSE_BETWEEN_EMAILS = Duration.ofMinutes(1);

    private static final Logger log = LoggerFactory.getLogger(EmailTokenService.class);

    private final SecureRandom random = new SecureRandom();
    private final EmailTokenRepository tokens;
    private final StreamBridge streamBridge;

    public EmailTokenService(EmailTokenRepository tokens, StreamBridge streamBridge) {
        this.tokens = tokens;
        this.streamBridge = streamBridge;
    }

    /** Sends a new link, unless the last one for this purpose is less than a minute old. */
    public void send(User user, EmailPurpose purpose) {
        EmailToken stored = tokens.findByUserIdAndPurpose(user.getId(), purpose)
                .orElseGet(() -> new EmailToken(user.getId(), purpose));
        Instant now = Instant.now();
        if (stored.getIssuedAt() != null && stored.getIssuedAt().plus(PAUSE_BETWEEN_EMAILS).isAfter(now)) {
            log.info("No {} email for user {}: the last one was just sent", purpose, user.getId());
            return;
        }
        byte[] secret = new byte[32];
        random.nextBytes(secret);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
        stored.renew(hash(token), now);
        tokens.saveAndFlush(stored);

        // Inside the transaction, so that nothing is saved when the broker is down.
        streamBridge.send("accountEmail-out-0", new AccountEmailEvent(purpose.name(), user.getEmail(), token,
                purpose.getValidity().toHours()));
        log.info("{} email requested for user {}", purpose, user.getId());
    }

    /** The id of the user a link was sent to. */
    public Long findUserId(String token, EmailPurpose purpose) {
        return tokens.findByTokenHash(hash(token))
                .filter(stored -> stored.getPurpose() == purpose && !stored.isExpired())
                .orElseThrow(() -> {
                    log.warn("Refused a {} link: unknown, expired or already used", purpose);
                    return new InvalidTokenException();
                })
                .getUserId();
    }

    /** Uses the link up. Lock the user first, so that this can't cross with {@link #send}. */
    public void redeem(String token) {
        // owasp-ignore-next-line A01:2021-004 -- the secret link is the permission
        if (tokens.deleteByTokenHash(hash(token)) == 0) {
            throw new InvalidTokenException();
        }
    }

    /** Makes every link sent to this user useless. */
    public void revokeAll(User user) {
        // owasp-ignore-next-line A01:2021-004 -- callers have checked the link or the admin role
        tokens.deleteByUserId(user.getId());
    }

    /** A plain hash is enough here: unlike a password, the token is too random to guess. */
    private static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        // owasp-ignore-next-line A09:2021-001 -- every Java has SHA-256, and the exception is passed on
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static class InvalidTokenException extends RuntimeException {
        public InvalidTokenException() {
            super("This link has expired or was already used. Ask for a new one.");
        }
    }
}
