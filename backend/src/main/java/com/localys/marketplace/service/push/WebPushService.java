package com.localys.marketplace.service.push;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Sends web push notifications to the browsers a user subscribed. Disabled (silently) until the
 * VAPID keys are configured: APP_PUSH_VAPID_PUBLIC_KEY / APP_PUSH_VAPID_PRIVATE_KEY.
 */
@Service
public class WebPushService {

    private static final Logger log = LoggerFactory.getLogger(WebPushService.class);
    private static final int MAX_BODY = 180;
    private static final int MAX_SUBSCRIPTIONS_PER_USER = 10;
    /** Push services this server will talk to; the endpoint comes from the browser, so it is checked. */
    private static final Set<String> PUSH_HOST_SUFFIXES = Set.of(
            ".googleapis.com", ".mozilla.com", ".mozaws.net", ".windows.com", ".push.apple.com", ".notify.windows.com");

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final String publicKey;
    private final PrivateKey privateKey;
    private final String subject;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public WebPushService(
            JdbcTemplate jdbc,
            ObjectMapper objectMapper,
            @Value("${app.push.vapid-public-key:}") String publicKey,
            @Value("${app.push.vapid-private-key:}") String privateKey,
            @Value("${app.push.subject:mailto:contact@localys.shop}") String subject
    ) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.subject = subject;
        PrivateKey key = null;
        if (!publicKey.isBlank() && !privateKey.isBlank()) {
            try {
                key = WebPushCrypto.decodePrivateKey(privateKey);
            } catch (Exception e) {
                log.error("Web push disabled: the VAPID private key could not be read", e);
            }
        } else {
            log.info("Web push disabled: APP_PUSH_VAPID_PUBLIC_KEY / APP_PUSH_VAPID_PRIVATE_KEY are not set");
        }
        this.privateKey = key;
        this.publicKey = key == null ? "" : publicKey.trim();
    }

    public boolean isEnabled() {
        return privateKey != null;
    }

    /** The application server key browsers need to subscribe; empty when push is disabled. */
    public String publicKey() {
        return publicKey;
    }

    public record Subscription(String endpoint, String p256dh, String auth) {}

    public record Message(String title, String body, String link, String tag) {}

    public void subscribe(Long userId, Subscription subscription, String userAgent) {
        if (subscription == null || !validEndpoint(subscription.endpoint())
                || !validKey(subscription.p256dh(), 65) || !validKey(subscription.auth(), 16)) {
            throw new IllegalArgumentException("Invalid push subscription");
        }
        String agent = userAgent == null ? null : userAgent.substring(0, Math.min(userAgent.length(), 255));
        // The same browser may move between accounts: the endpoint belongs to whoever subscribed last.
        jdbc.update("""
                insert into push_subscriptions (user_id, endpoint, p256dh, auth, user_agent)
                values (?, ?, ?, ?, ?)
                on conflict (endpoint) do update
                set user_id = excluded.user_id, p256dh = excluded.p256dh, auth = excluded.auth,
                    user_agent = excluded.user_agent, created_at = now()
                """, userId, subscription.endpoint(), subscription.p256dh(), subscription.auth(), agent);
        // Keep the newest few: old devices that never unsubscribed should not pile up.
        jdbc.update("""
                delete from push_subscriptions where user_id = ? and id not in (
                    select id from push_subscriptions where user_id = ? order by created_at desc limit ?)
                """, userId, userId, MAX_SUBSCRIPTIONS_PER_USER);
    }

    public void unsubscribe(Long userId, String endpoint) {
        jdbc.update("delete from push_subscriptions where user_id = ? and endpoint = ?", userId, endpoint);
    }

    public int countSubscriptions(Long userId) {
        Integer count = jdbc.queryForObject("select count(*) from push_subscriptions where user_id = ?", Integer.class, userId);
        return count == null ? 0 : count;
    }

    /** Best effort: failures are logged, dead subscriptions removed. */
    public void sendToUser(Long userId, Message message) {
        if (!isEnabled() || userId == null || message == null) {
            return;
        }
        List<Subscription> subscriptions = jdbc.query(
                "select endpoint, p256dh, auth from push_subscriptions where user_id = ?",
                (rs, i) -> new Subscription(rs.getString("endpoint"), rs.getString("p256dh"), rs.getString("auth")),
                userId);
        if (subscriptions.isEmpty()) {
            return;
        }
        byte[] payload = payload(message);
        for (Subscription subscription : subscriptions) {
            send(subscription, payload, message.tag() == null ? "normal" : "high");
        }
    }

    private void send(Subscription subscription, byte[] payload, String urgency) {
        try {
            URI endpoint = URI.create(subscription.endpoint());
            String audience = endpoint.getScheme() + "://" + endpoint.getAuthority();
            String token = WebPushCrypto.vapidToken(audience, subject, Instant.now().plus(Duration.ofHours(12)).getEpochSecond(), privateKey);
            byte[] body = WebPushCrypto.encrypt(payload, subscription.p256dh(), subscription.auth());
            HttpRequest request = HttpRequest.newBuilder(endpoint)
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "vapid t=" + token + ", k=" + publicKey)
                    .header("Content-Encoding", "aes128gcm")
                    .header("Content-Type", "application/octet-stream")
                    .header("TTL", "86400")
                    .header("Urgency", urgency)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                    .build();
            int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status == 404 || status == 410) {
                // The browser unsubscribed or the subscription expired.
                jdbc.update("delete from push_subscriptions where endpoint = ?", subscription.endpoint());
            } else if (status >= 200 && status < 300) {
                jdbc.update("update push_subscriptions set last_success_at = now() where endpoint = ?", subscription.endpoint());
            } else {
                log.warn("Push service answered {} for a subscription on {}", status, endpoint.getHost());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("Could not send a push notification: {}", e.getMessage());
        }
    }

    /** The format the Angular service worker shows, opening the link when the notification is clicked. */
    byte[] payload(Message message) {
        String link = message.link() == null || message.link().isBlank() ? "/notifications" : message.link();
        String body = message.body() == null ? "" : message.body();
        if (body.length() > MAX_BODY) {
            body = body.substring(0, MAX_BODY - 1) + "…";
        }
        Map<String, Object> notification = new LinkedHashMap<>();
        notification.put("title", message.title() == null ? "Localys" : message.title());
        notification.put("body", body);
        notification.put("icon", "/assets/icons/icon-192.png");
        notification.put("badge", "/assets/icons/favicon-48.png");
        if (message.tag() != null) {
            notification.put("tag", message.tag());
            notification.put("renotify", true);
        }
        notification.put("data", Map.of(
                "url", link,
                "onActionClick", Map.of("default", Map.of("operation", "navigateLastFocusedOrOpen", "url", link))));
        try {
            return objectMapper.writeValueAsString(Map.of("notification", notification)).getBytes(StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static boolean validEndpoint(String endpoint) {
        if (endpoint == null || endpoint.length() > 1000) {
            return false;
        }
        try {
            URI uri = URI.create(endpoint);
            String host = uri.getHost();
            return "https".equals(uri.getScheme()) && host != null
                    && PUSH_HOST_SUFFIXES.stream().anyMatch(suffix -> ("." + host).endsWith(suffix));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static boolean validKey(String value, int expectedBytes) {
        try {
            return value != null && value.length() < 200 && WebPushCrypto.decode(value).length == expectedBytes;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
