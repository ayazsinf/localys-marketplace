package com.localys.marketplace.service;

import com.localys.marketplace.dto.AdminUserDto;
import com.localys.marketplace.dto.PageResponse;
import com.localys.marketplace.exceptions.AccountException;
import com.localys.marketplace.model.UserEntity;
import com.localys.marketplace.model.enums.USER_ROLE;
import com.localys.marketplace.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;

/**
 * Lets admins find users and suspend the ones who break the rules. A suspended user cannot sign in
 * (their tokens are refused and their Keycloak login is disabled) and their listings disappear from
 * search, listing pages and carts until the suspension is lifted.
 */
@Service
public class AdminUserService {

    private static final Logger log = LoggerFactory.getLogger(AdminUserService.class);
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_REASON_LENGTH = 500;

    private final UserRepository userRepository;
    private final KeycloakAdminService keycloakAdminService;
    private final EmailService emailService;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactionTemplate;

    public AdminUserService(
            UserRepository userRepository,
            KeycloakAdminService keycloakAdminService,
            EmailService emailService,
            JdbcTemplate jdbc,
            TransactionTemplate transactionTemplate
    ) {
        this.userRepository = userRepository;
        this.keycloakAdminService = keycloakAdminService;
        this.emailService = emailService;
        this.jdbc = jdbc;
        this.transactionTemplate = transactionTemplate;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminUserDto> list(String query, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
        String trimmed = query == null ? "" : query.trim().toLowerCase();
        Page<UserEntity> users = trimmed.isEmpty()
                ? userRepository.findAllByOrderByCreatedAtDesc(pageable)
                : userRepository.search("%" + escapeLike(trimmed) + "%", pageable);
        return PageResponse.from(users, this::toDto);
    }

    public AdminUserDto suspend(Long adminId, Long userId, String rawReason) {
        String reason = rawReason == null ? "" : rawReason.trim();
        if (reason.isEmpty()) {
            throw new AccountException("SUSPENSION_REASON_REQUIRED", HttpStatus.BAD_REQUEST, "A reason is required.");
        }
        if (reason.length() > MAX_REASON_LENGTH) {
            throw new AccountException("SUSPENSION_REASON_TOO_LONG", HttpStatus.BAD_REQUEST, "The reason is too long.");
        }
        UserEntity suspended = transactionTemplate.execute(status -> {
            UserEntity user = load(userId);
            if (user.getId().equals(adminId)) {
                throw new AccountException("CANNOT_SUSPEND_SELF", HttpStatus.BAD_REQUEST, "You cannot suspend your own account.");
            }
            if (user.getRole() == USER_ROLE.ROLE_ADMIN) {
                throw new AccountException("CANNOT_SUSPEND_ADMIN", HttpStatus.FORBIDDEN, "Administrators cannot be suspended here.");
            }
            if (user.isDeleted()) {
                throw AccountException.deleted();
            }
            boolean alreadySuspended = user.isSuspended();
            user.setSuspendedAt(alreadySuspended ? user.getSuspendedAt() : OffsetDateTime.now());
            user.setSuspensionReason(reason);
            user.setSuspendedBy(userRepository.getReferenceById(adminId));
            user.setEnabled(false);
            // Offers on their listings can no longer lead to a sale.
            jdbc.update("update offers set status = 'DECLINED' where seller_id = ? and status in ('PENDING', 'COUNTERED', 'ACCEPTED')", userId);
            return userRepository.save(user);
        });
        syncKeycloak(suspended, false);
        emailService.sendAccountSuspendedEmail(suspended, reason);
        return transactionTemplate.execute(status -> toDto(load(userId)));
    }

    public AdminUserDto unsuspend(Long userId) {
        UserEntity user = transactionTemplate.execute(status -> {
            UserEntity loaded = load(userId);
            if (loaded.isDeleted()) {
                throw AccountException.deleted();
            }
            loaded.setSuspendedAt(null);
            loaded.setSuspensionReason(null);
            loaded.setSuspendedBy(null);
            loaded.setEnabled(true);
            return userRepository.save(loaded);
        });
        syncKeycloak(user, true);
        return transactionTemplate.execute(status -> toDto(load(userId)));
    }

    /** Best effort: our own check already refuses the account's tokens whatever Keycloak says. */
    private void syncKeycloak(UserEntity user, boolean enabled) {
        String keycloakId = user.getKeycloakId();
        if (keycloakId == null || keycloakId.startsWith("local_")) {
            return;
        }
        try {
            keycloakAdminService.setUserEnabled(keycloakId, enabled);
        } catch (RuntimeException ex) {
            log.warn("Could not {} Keycloak user {} for account {}", enabled ? "enable" : "disable", keycloakId, user.getId(), ex);
        }
    }

    private UserEntity load(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
    }

    private AdminUserDto toDto(UserEntity user) {
        Long activeListings = jdbc.queryForObject("""
                select count(*) from products p join vendors v on v.id = p.vendor_id
                where v.user_id = ? and p.active = true and p.removed_at is null
                """, Long.class, user.getId());
        Long reports = jdbc.queryForObject("""
                select count(*) from listing_reports r
                join products p on p.id = r.product_id join vendors v on v.id = p.vendor_id
                where v.user_id = ?
                """, Long.class, user.getId());
        return new AdminUserDto(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getDisplayName(),
                user.getRole() != null ? user.getRole().name() : null,
                user.getCreatedAt(),
                user.isEmailVerified(),
                user.getSuspendedAt(),
                user.getSuspensionReason(),
                user.getDeletedAt(),
                activeListings == null ? 0 : activeListings,
                reports == null ? 0 : reports
        );
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
