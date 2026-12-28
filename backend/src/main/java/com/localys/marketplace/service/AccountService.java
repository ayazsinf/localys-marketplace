package com.localys.marketplace.service;

import com.localys.marketplace.exceptions.AccountException;
import com.localys.marketplace.model.Product;
import com.localys.marketplace.model.UserEntity;
import com.localys.marketplace.model.Vendor;
import com.localys.marketplace.model.enums.EmailCategory;
import com.localys.marketplace.model.enums.ListingRemovalReason;
import com.localys.marketplace.repository.ProductRepository;
import com.localys.marketplace.repository.UserRepository;
import com.localys.marketplace.repository.VendorRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The user's own rights over their account (GDPR): a copy of their data, and closing the account.
 *
 * <p>Closing keeps the user row, anonymised, because other people's orders, reviews and
 * conversations point at it and sales records must be kept for accounting. Everything that is only
 * the user's own (favorites, saved searches, notifications, blocks, unused addresses) is deleted,
 * their listings are taken offline and their Keycloak login is removed.
 */
@Service
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);
    static final String DELETED_DISPLAY_NAME = "Deleted user";

    private final UserRepository userRepository;
    private final VendorRepository vendorRepository;
    private final ProductRepository productRepository;
    private final ProductService productService;
    private final KeycloakAdminService keycloakAdminService;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactionTemplate;
    private final EmailService emailService;

    public AccountService(
            UserRepository userRepository,
            VendorRepository vendorRepository,
            ProductRepository productRepository,
            ProductService productService,
            KeycloakAdminService keycloakAdminService,
            JdbcTemplate jdbc,
            TransactionTemplate transactionTemplate,
            EmailService emailService
    ) {
        this.userRepository = userRepository;
        this.vendorRepository = vendorRepository;
        this.productRepository = productRepository;
        this.productService = productService;
        this.keycloakAdminService = keycloakAdminService;
        this.jdbc = jdbc;
        this.transactionTemplate = transactionTemplate;
        this.emailService = emailService;
    }

    /**
     * Closes the account. Refused while money is still moving for one of the user's purchases or
     * sales, so neither side of a transaction is left without a counterpart.
     */
    public void deleteAccount(Long userId) {
        Closed closed = transactionTemplate.execute(status -> anonymise(userId));
        emailService.sendAccountClosedEmail(closed.email(), closed.name());
        String keycloakId = closed.keycloakId();
        // After the commit: if Keycloak is unreachable the account is still closed here and its
        // tokens are refused, so the login can be cleaned up later without risk.
        if (keycloakId != null && !keycloakId.startsWith("local_")) {
            try {
                keycloakAdminService.deleteUser(keycloakId);
            } catch (RuntimeException ex) {
                log.warn("Account {} closed but its Keycloak user {} could not be deleted", userId, keycloakId, ex);
            }
        }
    }

    private record Closed(String keycloakId, String email, String name) {}

    private Closed anonymise(Long userId) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        if (user.isDeleted()) {
            throw AccountException.deleted();
        }
        if (hasTransactionsInProgress(userId)) {
            throw new AccountException("ACCOUNT_HAS_OPEN_TRANSACTIONS", HttpStatus.CONFLICT,
                    "Finish your orders, sales and disputes in progress before closing your account.");
        }

        Optional<Vendor> vendor = vendorRepository.findByUserId(userId);
        vendor.ifPresent(this::closeListings);

        jdbc.update("update offers set status = 'WITHDRAWN' where buyer_id = ? and status in ('PENDING', 'COUNTERED', 'ACCEPTED')", userId);
        jdbc.update("update offers set status = 'DECLINED' where seller_id = ? and status in ('PENDING', 'COUNTERED', 'ACCEPTED')", userId);
        jdbc.update("delete from favorites where user_id = ?", userId);
        jdbc.update("delete from saved_searches where user_id = ?", userId);
        jdbc.update("delete from notifications where user_id = ?", userId);
        jdbc.update("delete from contact_messages where user_id = ?", userId);
        jdbc.update("delete from push_subscriptions where user_id = ?", userId);
        jdbc.update("delete from account_tokens where user_id = ?", userId);
        jdbc.update("delete from user_blocks where blocker_id = ? or blocked_id = ?", userId, userId);
        jdbc.update("delete from cart_items where cart_id in (select id from carts where user_id = ? and status = 'ACTIVE')", userId);
        jdbc.update("delete from carts where user_id = ? and status = 'ACTIVE'", userId);
        // Addresses on past orders stay: they are part of the sales record.
        jdbc.update("""
                delete from addresses a
                where a.user_id = ?
                  and not exists (select 1 from orders o where o.shipping_address_id = a.id or o.billing_address_id = a.id)
                """, userId);

        vendor.ifPresent(v -> {
            v.setShopName(DELETED_DISPLAY_NAME);
            v.setLegalName(null);
            v.setVatNumber(null);
            v.setIban(null);
            vendorRepository.save(v);
        });

        Closed closed = new Closed(user.getKeycloakId(), user.getEmail(), user.getDisplayName());
        user.setUsername("deleted-user-" + user.getId());
        user.setEmail(null);
        user.setDisplayName(DELETED_DISPLAY_NAME);
        user.setPhone(null);
        user.setPassword("{deleted}");
        user.setEmailVerified(false);
        user.setVacationMode(false);
        user.setVacationMessage(null);
        user.setEmailOptOuts(EmailCategory.format(EnumSet.allOf(EmailCategory.class)));
        user.setEnabled(false);
        user.setDeletedAt(OffsetDateTime.now());
        userRepository.save(user);
        return closed;
    }

    private boolean hasTransactionsInProgress(Long userId) {
        Integer orders = jdbc.queryForObject("""
                select count(*) from order_items oi
                join orders o on o.id = oi.order_id
                left join vendors v on v.id = oi.vendor_id
                where (o.user_id = ? or v.user_id = ?)
                  and (o.status in ('PAYMENT_PENDING', 'PAYMENT_CONFIRMING', 'PAID', 'SHIPPED')
                       or oi.escrow_status in ('HELD', 'DISPUTED'))
                """, Integer.class, userId, userId);
        Integer disputes = jdbc.queryForObject(
                "select count(*) from disputes where (buyer_id = ? or seller_id = ?) and status in ('OPEN', 'CONTESTED')",
                Integer.class, userId, userId);
        return (orders != null && orders > 0) || (disputes != null && disputes > 0);
    }

    private void closeListings(Vendor vendor) {
        List<Product> online = productRepository.findVisibleForVendor(vendor.getId(), OffsetDateTime.now());
        for (Product product : online) {
            if (product.getRemovedAt() == null) {
                productService.removeProductForVendor(product.getId(), vendor,
                        ListingRemovalReason.NO_LONGER_AVAILABLE, "Account closed");
            }
        }
    }

    /**
     * Everything the platform holds about the user, as plain rows (GDPR right of access and
     * portability). Other people's personal data is left out: only ids point at them.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> exportData(Long userId) {
        Map<String, Object> export = new LinkedHashMap<>();
        export.put("exportedAt", OffsetDateTime.now().toString());

        Map<String, Object> profile = new LinkedHashMap<>(jdbc.queryForMap("""
                select id, username, email, display_name, phone, email_verified, vacation_mode, vacation_message,
                       email_opt_outs, stripe_account_id, created_at, updated_at
                from users where id = ?
                """, userId));
        export.put("profile", profile);
        export.put("addresses", rows("select * from addresses where user_id = ?", userId));
        export.put("listings", rows("""
                select p.id, p.name, p.description, p.brand, p.price, p.currency, p.item_condition, p.location_text,
                       p.active, p.moderation_status, p.removal_reason, p.listed_at, p.expires_at, p.removed_at, p.created_at
                from products p join vendors v on v.id = p.vendor_id
                where v.user_id = ? order by p.created_at
                """, userId));
        export.put("listingImages", rows("""
                select i.product_id, i.url from product_images i
                join products p on p.id = i.product_id join vendors v on v.id = p.vendor_id
                where v.user_id = ? order by i.product_id, i.sort_order
                """, userId));
        export.put("purchases", rows("""
                select o.id, o.status, o.total_amount, o.shipping_price, o.currency, o.shipping_method,
                       o.payment_method, o.paid_at, o.created_at
                from orders o where o.user_id = ? order by o.created_at
                """, userId));
        export.put("purchasedItems", rows("""
                select oi.order_id, oi.product_id, oi.product_name_snapshot, oi.quantity, oi.line_total, oi.currency,
                       oi.tracking_number, oi.shipped_at, oi.delivered_at, oi.refund_amount, oi.refunded_at
                from order_items oi join orders o on o.id = oi.order_id
                where o.user_id = ? order by oi.order_id
                """, userId));
        export.put("sales", rows("""
                select oi.order_id, oi.product_id, oi.product_name_snapshot, oi.quantity, oi.line_total, oi.currency,
                       oi.commission_amount, oi.payout_amount, oi.paid_out_at, oi.tracking_number, oi.shipped_at,
                       oi.delivered_at, oi.refund_amount, oi.refunded_at
                from order_items oi join vendors v on v.id = oi.vendor_id
                where v.user_id = ? order by oi.order_id
                """, userId));
        export.put("offers", rows("select * from offers where buyer_id = ? or seller_id = ? order by created_at", userId, userId));
        export.put("messagesSent", rows("select * from messages where sender_id = ? order by created_at", userId));
        export.put("reviewsWritten", rows("select * from reviews where reviewer_id = ? order by created_at", userId));
        export.put("reviewsReceived", rows("select * from reviews where reviewee_id = ? order by created_at", userId));
        export.put("favorites", rows("select product_id, created_at from favorites where user_id = ? order by created_at", userId));
        export.put("savedSearches", rows("select * from saved_searches where user_id = ? order by created_at", userId));
        export.put("reportsMade", rows("select * from listing_reports where reporter_id = ? order by created_at", userId));
        export.put("blockedUsers", rows("select blocked_id, created_at from user_blocks where blocker_id = ?", userId));
        export.put("disputes", rows("select * from disputes where buyer_id = ? or seller_id = ? order by created_at", userId, userId));
        export.put("pushDevices", rows("select user_agent, created_at, last_success_at from push_subscriptions where user_id = ? order by created_at", userId));
        export.put("contactMessages", rows("select id, name, email, subject, message, created_at from contact_messages where user_id = ? order by created_at", userId));
        return export;
    }

    private List<Map<String, Object>> rows(String sql, Object... args) {
        return jdbc.queryForList(sql, args);
    }
}
