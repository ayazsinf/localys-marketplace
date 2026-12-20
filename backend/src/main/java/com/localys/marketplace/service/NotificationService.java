package com.localys.marketplace.service;

import com.localys.marketplace.dto.NotificationDto;
import com.localys.marketplace.model.Notification;
import com.localys.marketplace.model.Offer;
import com.localys.marketplace.model.Product;
import com.localys.marketplace.model.SavedSearch;
import com.localys.marketplace.model.UserEntity;
import com.localys.marketplace.model.enums.NotificationType;
import com.localys.marketplace.repository.NotificationRepository;
import com.localys.marketplace.service.push.PushEvent;
import com.localys.marketplace.service.push.WebPushService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final EmailService emailService;
    private final LocalizationService localizationService;
    private final ApplicationEventPublisher events;

    public NotificationService(
            NotificationRepository notificationRepository,
            EmailService emailService,
            LocalizationService localizationService,
            ApplicationEventPublisher events
    ) {
        this.notificationRepository = notificationRepository;
        this.emailService = emailService;
        this.localizationService = localizationService;
        this.events = events;
    }

    /** Stores the notification and pushes it to the browsers the user subscribed (after commit). */
    private void save(Notification notification) {
        notificationRepository.save(notification);
        if (notification.getUser() != null) {
            events.publishEvent(new PushEvent(notification.getUser().getId(), new WebPushService.Message(
                    notification.getTitle(), notification.getMessage(), notification.getLink(), null)));
        }
    }

    public void createProductCreatedNotification(UserEntity user, Product product) {
        if (user == null || product == null) {
            return;
        }
        Notification notification = new Notification();
        notification.setUser(user);
        notification.setType(NotificationType.PRODUCT_CREATED);
        notification.setTitle(localizationService.message("notification.product.submitted.title"));
        notification.setMessage(localizationService.message("notification.product.submitted.message", product.getName()));
        notification.setLink("/listings");
        notification.setRead(false);
        save(notification);
        emailService.sendProductCreatedEmail(user, product);
    }

    public void createProductPendingReviewNotification(UserEntity admin, Product product) {
        if (admin == null || product == null) {
            return;
        }
        Notification notification = new Notification();
        notification.setUser(admin);
        notification.setType(NotificationType.PRODUCT_PENDING_REVIEW);
        notification.setTitle(localizationService.message("notification.product.pending-admin.title"));
        notification.setMessage(localizationService.message("notification.product.pending-admin.message", product.getName()));
        notification.setLink("/admin/listings");
        notification.setRead(false);
        save(notification);
        emailService.sendAdminProductPendingEmail(admin, product);
    }

    public void createProductApprovedNotification(UserEntity user, Product product) {
        createModerationNotification(
                user,
                product,
                NotificationType.PRODUCT_APPROVED,
                localizationService.message("notification.product.approved.title"),
                localizationService.message("notification.product.approved.message", product.getName()),
                true
        );
    }

    public void createProductRejectedNotification(UserEntity user, Product product) {
        createModerationNotification(
                user,
                product,
                NotificationType.PRODUCT_REJECTED,
                localizationService.message("notification.product.rejected.title"),
                localizationService.message(
                        "notification.product.rejected.message",
                        product.getName(),
                        product.getModerationReason()
                ),
                false
        );
    }

    public void createFavoriteAddedNotification(UserEntity recipient, UserEntity actor, Product product) {
        if (recipient == null || actor == null || product == null) {
            return;
        }
        Notification notification = new Notification();
        notification.setUser(recipient);
        notification.setType(NotificationType.FAVORITE_ADDED);
        notification.setTitle(localizationService.message("notification.favorite.title"));
        notification.setMessage(formatFavoriteMessage(actor, product));
        notification.setLink("/products/" + product.getId());
        notification.setRead(false);
        save(notification);
        emailService.sendFavoriteAddedEmail(recipient, actor, product);
    }

    public void createOrderPaidNotification(UserEntity buyer, Long orderId) {
        saveOrderNotification(
                buyer,
                NotificationType.ORDER_PAID,
                "notification.order.paid",
                "/orders/" + orderId,
                String.valueOf(orderId)
        );
    }

    public void createOrderSoldNotification(UserEntity seller, String productName) {
        saveOrderNotification(seller, NotificationType.ORDER_SOLD, "notification.order.sold", "/orders?tab=sales", productName);
    }

    public void createOrderShippedNotification(UserEntity buyer, Long orderId, String productName, String trackingNumber) {
        saveOrderNotification(
                buyer,
                NotificationType.ORDER_SHIPPED,
                "notification.order.shipped",
                "/orders/" + orderId,
                productName,
                String.valueOf(orderId),
                trackingNumber
        );
    }

    public void createDisputeOpenedNotification(UserEntity seller, String productName) {
        saveOrderNotification(seller, NotificationType.DISPUTE_OPENED, "notification.dispute.opened",
                "/orders?tab=sales", productName);
    }

    public void createDisputeContestedNotification(UserEntity admin, String productName) {
        saveOrderNotification(admin, NotificationType.DISPUTE_OPENED, "notification.dispute.contested",
                "/admin/disputes", productName);
    }

    /** Tells one party how a dispute ended; {@code refunded} is the outcome. */
    public void createDisputeClosedNotification(UserEntity recipient, String productName, boolean refunded, String link) {
        saveOrderNotification(recipient, NotificationType.DISPUTE_CLOSED,
                refunded ? "notification.dispute.closed-refund" : "notification.dispute.closed-release",
                link, productName);
    }

    public void createOrderRefundedNotification(UserEntity buyer, Long orderId, String productName,
                                                BigDecimal amount, String currency) {
        saveOrderNotification(buyer, NotificationType.ORDER_REFUNDED, "notification.order.refunded",
                "/orders/" + orderId, productName, formatPrice(amount, currency));
    }

    public void createPaymentReleasedNotification(UserEntity seller, String productName, BigDecimal amount, String currency) {
        saveOrderNotification(seller, NotificationType.PAYMENT_RELEASED, "notification.payment.released",
                "/orders?tab=sales", productName, formatPrice(amount, currency));
    }

    public void createOrderDeliveredNotification(UserEntity seller, String productName) {
        saveOrderNotification(
                seller,
                NotificationType.ORDER_DELIVERED,
                "notification.order.delivered",
                "/orders?tab=sales",
                productName
        );
    }

    public void createReviewReceivedNotification(UserEntity reviewee, String productName, int rating) {
        saveOrderNotification(
                reviewee,
                NotificationType.REVIEW_RECEIVED,
                "notification.review.received",
                "/users/" + reviewee.getId(),
                productName,
                String.valueOf(rating)
        );
    }

    public void createListingReportedNotification(UserEntity admin, Product product) {
        saveOrderNotification(
                admin,
                NotificationType.LISTING_REPORTED,
                "notification.listing.reported",
                "/admin/reports",
                product.getName()
        );
    }

    /** The amount is quoted so the frontend can extract it. */
    public void createOfferNotification(UserEntity recipient, Offer offer, OfferService.OfferEvent event) {
        NotificationType type = switch (event) {
            case RECEIVED -> NotificationType.OFFER_RECEIVED;
            case COUNTERED -> NotificationType.OFFER_COUNTERED;
            case ACCEPTED -> NotificationType.OFFER_ACCEPTED;
            case DECLINED -> NotificationType.OFFER_DECLINED;
        };
        boolean toBuyer = recipient.getId().equals(offer.getBuyer().getId());
        saveOrderNotification(
                recipient,
                type,
                "notification.offer." + event.name().toLowerCase(),
                toBuyer ? "/offers?tab=sent" : "/offers?tab=received",
                offer.getProduct().getName(),
                formatPrice(offer.getAmount(), offer.getCurrency())
        );
    }

    /** The link reopens the home page with the saved filters applied. */
    public void createSavedSearchMatchNotification(UserEntity user, SavedSearch search, long matches) {
        saveOrderNotification(
                user,
                NotificationType.SAVED_SEARCH_MATCH,
                "notification.saved-search.match",
                savedSearchLink(search),
                String.valueOf(matches),
                search.getName()
        );
    }

    private String savedSearchLink(SavedSearch search) {
        List<String> params = new ArrayList<>();
        if (search.getQuery() != null) {
            params.add("q=" + URLEncoder.encode(search.getQuery(), StandardCharsets.UTF_8));
        }
        if (search.getCategory() != null) {
            params.add("categoryId=" + search.getCategory().getId());
        }
        if (search.getMinPrice() != null) {
            params.add("minPrice=" + search.getMinPrice().stripTrailingZeros().toPlainString());
        }
        if (search.getMaxPrice() != null) {
            params.add("maxPrice=" + search.getMaxPrice().stripTrailingZeros().toPlainString());
        }
        if (search.getConditions() != null) {
            params.add("condition=" + search.getConditions());
        }
        if (search.getDelivery() != null) {
            params.add("delivery=" + search.getDelivery());
        }
        if (search.getLatitude() != null && search.getLongitude() != null && search.getRadiusKm() != null) {
            params.add("lat=" + search.getLatitude());
            params.add("lng=" + search.getLongitude());
            params.add("radiusKm=" + BigDecimal.valueOf(search.getRadiusKm()).stripTrailingZeros().toPlainString());
            if (search.getLocationLabel() != null) {
                params.add("place=" + URLEncoder.encode(search.getLocationLabel(), StandardCharsets.UTF_8));
            }
        }
        String link = params.isEmpty() ? "/" : "/?" + String.join("&", params);
        // notifications.link is 500 chars; a long non-ASCII query can exceed it once encoded.
        return link.length() <= 500 ? link : "/saved-searches";
    }

    /** Prices are quoted so the frontend can extract and re-localize them. */
    public void createPriceDropNotification(UserEntity user, Product product, BigDecimal previousPrice) {
        saveOrderNotification(
                user,
                NotificationType.PRICE_DROP,
                "notification.price.drop",
                "/products/" + product.getId(),
                product.getName(),
                formatPrice(product.getPrice(), product.getCurrency()),
                formatPrice(previousPrice, product.getCurrency())
        );
    }

    private String formatPrice(BigDecimal amount, String currency) {
        return amount.setScale(2, RoundingMode.HALF_UP).toPlainString() + " " + currency;
    }

    /** Order ids are passed as strings so MessageFormat does not render them as "1,234". */
    private void saveOrderNotification(
            UserEntity user,
            NotificationType type,
            String messageKey,
            String link,
            Object... args
    ) {
        if (user == null) {
            return;
        }
        Notification notification = new Notification();
        notification.setUser(user);
        notification.setType(type);
        notification.setTitle(localizationService.message(messageKey + ".title"));
        notification.setMessage(localizationService.message(messageKey + ".message", args));
        notification.setLink(link);
        notification.setRead(false);
        save(notification);
        emailService.sendNotificationEmail(user, type, notification.getTitle(), notification.getMessage(), link);
    }

    public List<NotificationDto> listForUser(Long userId) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toDto)
                .toList();
    }

    public long countUnread(Long userId) {
        return notificationRepository.countByUserIdAndReadFalse(userId);
    }

    public void markRead(Long userId, Long notificationId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new IllegalArgumentException("Notification not found"));
        if (!notification.getUser().getId().equals(userId)) {
            throw new IllegalArgumentException("Notification not found");
        }
        if (!notification.isRead()) {
            notification.setRead(true);
            notification.setReadAt(OffsetDateTime.now());
            notificationRepository.save(notification);
        }
    }

    public void markAllRead(Long userId) {
        List<Notification> notifications = notificationRepository.findByUserIdOrderByCreatedAtDesc(userId);
        OffsetDateTime now = OffsetDateTime.now();
        for (Notification notification : notifications) {
            if (!notification.isRead()) {
                notification.setRead(true);
                notification.setReadAt(now);
            }
        }
        notificationRepository.saveAll(notifications);
    }

    private NotificationDto toDto(Notification notification) {
        return new NotificationDto(
                notification.getId(),
                notification.getType().name(),
                notification.getTitle(),
                notification.getMessage(),
                notification.getLink(),
                notification.isRead(),
                notification.getCreatedAt()
        );
    }

    private String formatFavoriteMessage(UserEntity actor, Product product) {
        String name = actor.getDisplayName();
        if (name == null || name.isBlank()) {
            name = actor.getUsername();
        }
        if (name == null || name.isBlank()) {
            name = "Someone";
        }
        return localizationService.message("notification.favorite.message", name, product.getName());
    }

    private void createModerationNotification(
            UserEntity user,
            Product product,
            NotificationType type,
            String title,
            String message,
            boolean approved
    ) {
        if (user == null || product == null) {
            return;
        }
        Notification notification = new Notification();
        notification.setUser(user);
        notification.setType(type);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setLink("/listings");
        notification.setRead(false);
        save(notification);
        if (approved) {
            emailService.sendProductApprovedEmail(user, product);
        } else {
            emailService.sendProductRejectedEmail(user, product);
        }
    }
}
