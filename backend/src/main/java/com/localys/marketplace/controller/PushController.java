package com.localys.marketplace.controller;

import com.localys.marketplace.model.CustomUserDetails;
import com.localys.marketplace.service.push.WebPushService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Web push for the signed-in user's browsers. */
@RestController
@RequestMapping("/api/push")
public class PushController {

    private final WebPushService webPushService;

    public PushController(WebPushService webPushService) {
        this.webPushService = webPushService;
    }

    /** The VAPID public key; {@code enabled} is false while the server has no keys configured. */
    @GetMapping("/config")
    public Map<String, Object> config(@AuthenticationPrincipal CustomUserDetails user) {
        return Map.of(
                "enabled", webPushService.isEnabled(),
                "publicKey", webPushService.publicKey(),
                "devices", webPushService.countSubscriptions(user.getUserId()));
    }

    /** Body: the browser's PushSubscription as JSON ({endpoint, keys: {p256dh, auth}}). */
    @PostMapping("/subscriptions")
    public ResponseEntity<Void> subscribe(
            @AuthenticationPrincipal CustomUserDetails user,
            @RequestBody SubscriptionRequest request,
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent
    ) {
        if (!webPushService.isEnabled()) {
            return ResponseEntity.status(503).build();
        }
        if (request == null || request.keys() == null) {
            throw new IllegalArgumentException("Invalid push subscription");
        }
        webPushService.subscribe(user.getUserId(),
                new WebPushService.Subscription(request.endpoint(), request.keys().p256dh(), request.keys().auth()),
                userAgent);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/subscriptions")
    public ResponseEntity<Void> unsubscribe(
            @AuthenticationPrincipal CustomUserDetails user,
            @RequestBody UnsubscribeRequest request
    ) {
        if (request != null && request.endpoint() != null) {
            webPushService.unsubscribe(user.getUserId(), request.endpoint());
        }
        return ResponseEntity.noContent().build();
    }

    public record SubscriptionRequest(String endpoint, Keys keys) {}

    public record Keys(String p256dh, String auth) {}

    public record UnsubscribeRequest(String endpoint) {}
}
