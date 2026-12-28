package com.localys.marketplace.service;

import com.localys.marketplace.model.AccountToken;
import com.localys.marketplace.model.UserEntity;
import com.localys.marketplace.model.enums.AccountTokenPurpose;
import com.localys.marketplace.repository.AccountTokenRepository;
import com.localys.marketplace.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Email links that confirm an address or set a new password. Keycloak stays the source of truth:
 * this service only proves the user controls the mailbox, then asks Keycloak to make the change.
 */
@Service
public class AccountTokenService {

    private static final Logger log = LoggerFactory.getLogger(AccountTokenService.class);

    static final Duration VERIFY_EMAIL_TTL = Duration.ofDays(3);
    static final Duration RESET_PASSWORD_TTL = Duration.ofHours(1);

    private final AccountTokenRepository tokenRepository;
    private final UserRepository userRepository;
    private final KeycloakAdminService keycloakAdminService;
    private final EmailService emailService;
    private final SecureRandom random = new SecureRandom();

    public AccountTokenService(AccountTokenRepository tokenRepository,
                               UserRepository userRepository,
                               KeycloakAdminService keycloakAdminService,
                               EmailService emailService) {
        this.tokenRepository = tokenRepository;
        this.userRepository = userRepository;
        this.keycloakAdminService = keycloakAdminService;
        this.emailService = emailService;
    }

    /** First sign-in of a new account: a welcome email that also asks to confirm the address. */
    @Transactional
    public void sendWelcome(UserEntity user) {
        if (user.isEmailVerified() || isBlank(user.getEmail())) {
            emailService.sendWelcomeEmail(user, null);
            return;
        }
        emailService.sendWelcomeEmail(user, verificationLink(user));
    }

    /** "Send the link again", from the banner shown while the address is unconfirmed. */
    @Transactional
    public void resendVerification(Long userId) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        if (user.isEmailVerified()) {
            throw new IllegalArgumentException("Email already verified");
        }
        if (isBlank(user.getEmail())) {
            throw new IllegalArgumentException("Email is missing");
        }
        emailService.sendVerifyEmail(user, verificationLink(user));
    }

    @Transactional
    public void verifyEmail(String rawToken) {
        AccountToken token = usableToken(rawToken, AccountTokenPurpose.VERIFY_EMAIL);
        UserEntity user = token.getUser();
        // The link confirms the address it was sent to; after an email change it proves nothing.
        if (!token.getEmail().equalsIgnoreCase(user.getEmail())) {
            throw new IllegalArgumentException("Invalid or expired link");
        }
        keycloakAdminService.markEmailVerified(user.getKeycloakId(), user.getEmail());
        user.setEmailVerified(true);
        token.setUsedAt(OffsetDateTime.now());
    }

    /**
     * Accepts a username or an email address. Always succeeds, so the form cannot be used to find
     * out who has an account. One email per matching account, each naming its username.
     */
    @Transactional
    public void requestPasswordReset(String identifier) {
        if (isBlank(identifier)) {
            return;
        }
        String value = identifier.trim();
        Set<UserEntity> accounts = new LinkedHashSet<>();
        userRepository.findByUsername(value).ifPresent(accounts::add);
        if (value.contains("@")) {
            accounts.addAll(userRepository.findByEmailIgnoreCase(value));
        }
        for (UserEntity user : accounts) {
            if (user.isDeleted() || user.isSuspended() || !user.isEnabled() || isBlank(user.getEmail())) {
                continue;
            }
            String link = issue(user, AccountTokenPurpose.RESET_PASSWORD, RESET_PASSWORD_TTL, "/reset-password");
            emailService.sendPasswordResetEmail(user, link);
        }
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        AccountToken token = usableToken(rawToken, AccountTokenPurpose.RESET_PASSWORD);
        UserEntity user = token.getUser();
        keycloakAdminService.resetPassword(user.getKeycloakId(), newPassword);
        token.setUsedAt(OffsetDateTime.now());
        log.info("Password reset for user {}", user.getId());
    }

    /** Used and expired links are useless; keep them a day for support questions, then drop them. */
    @Scheduled(cron = "${app.account-tokens.cleanup-cron:0 40 3 * * *}")
    @Transactional
    public void deleteExpired() {
        tokenRepository.deleteExpiredBefore(OffsetDateTime.now().minusDays(1));
    }

    private String verificationLink(UserEntity user) {
        return issue(user, AccountTokenPurpose.VERIFY_EMAIL, VERIFY_EMAIL_TTL, "/verify-email");
    }

    private String issue(UserEntity user, AccountTokenPurpose purpose, Duration ttl, String path) {
        tokenRepository.deleteOpen(user.getId(), purpose);
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        AccountToken token = new AccountToken();
        token.setUser(user);
        token.setPurpose(purpose);
        token.setTokenHash(hash(raw));
        token.setEmail(user.getEmail());
        token.setExpiresAt(OffsetDateTime.now().plus(ttl));
        tokenRepository.save(token);
        return path + "?token=" + raw;
    }

    private AccountToken usableToken(String rawToken, AccountTokenPurpose purpose) {
        if (isBlank(rawToken) || rawToken.length() > 100) {
            throw new IllegalArgumentException("Invalid or expired link");
        }
        AccountToken token = tokenRepository.findByTokenHashAndPurpose(hash(rawToken.trim()), purpose)
                .filter(candidate -> candidate.isUsable(OffsetDateTime.now()))
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired link"));
        UserEntity user = token.getUser();
        if (user.isDeleted() || user.isSuspended()) {
            throw new IllegalArgumentException("Invalid or expired link");
        }
        return token;
    }

    static String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
