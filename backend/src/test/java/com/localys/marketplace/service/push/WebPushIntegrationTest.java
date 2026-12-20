package com.localys.marketplace.service.push;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.localys.marketplace.model.UserEntity;
import com.localys.marketplace.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.security.interfaces.ECPublicKey;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebPushIntegrationTest extends IntegrationTest {

    @Autowired
    private WebPushService webPushService;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void subscriptionsBelongToTheLastAccountThatSubscribedTheBrowser() throws Exception {
        UserEntity first = data.user("push-first");
        UserEntity second = data.user("push-second");
        WebPushService.Subscription browser = browserSubscription();

        webPushService.subscribe(first.getId(), browser, "Firefox");
        assertThat(webPushService.countSubscriptions(first.getId())).isEqualTo(1);

        // Same browser, another account signs in and subscribes.
        webPushService.subscribe(second.getId(), browser, "Firefox");
        assertThat(webPushService.countSubscriptions(first.getId())).isZero();
        assertThat(webPushService.countSubscriptions(second.getId())).isEqualTo(1);

        webPushService.unsubscribe(second.getId(), browser.endpoint());
        assertThat(webPushService.countSubscriptions(second.getId())).isZero();
    }

    @Test
    void refusesEndpointsThatAreNotPushServices() throws Exception {
        UserEntity user = data.user("push-bad");
        WebPushService.Subscription valid = browserSubscription();

        for (String endpoint : new String[]{"http://fcm.googleapis.com/fcm/send/x", "https://localhost/admin",
                "https://169.254.169.254/latest", "https://evil-googleapis.com/x"}) {
            assertThatThrownBy(() -> webPushService.subscribe(user.getId(),
                    new WebPushService.Subscription(endpoint, valid.p256dh(), valid.auth()), null))
                    .hasMessage("Invalid push subscription");
        }
        assertThatThrownBy(() -> webPushService.subscribe(user.getId(),
                new WebPushService.Subscription(valid.endpoint(), "not-a-key", valid.auth()), null))
                .hasMessage("Invalid push subscription");
        assertThat(webPushService.countSubscriptions(user.getId())).isZero();
    }

    @Test
    void payloadOpensTheLinkWhenClicked() throws Exception {
        JsonNode json = objectMapper.readTree(webPushService.payload(new WebPushService.Message(
                "Ada", "x".repeat(500), "/messages?conversationId=4", "conversation-4")));

        JsonNode notification = json.get("notification");
        assertThat(notification.get("title").asText()).isEqualTo("Ada");
        assertThat(notification.get("body").asText()).hasSize(180).endsWith("…");
        assertThat(notification.get("tag").asText()).isEqualTo("conversation-4");
        assertThat(notification.at("/data/onActionClick/default/operation").asText()).isEqualTo("navigateLastFocusedOrOpen");
        assertThat(notification.at("/data/onActionClick/default/url").asText()).isEqualTo("/messages?conversationId=4");
    }

    private static WebPushService.Subscription browserSubscription() throws Exception {
        byte[] auth = new byte[16];
        new java.security.SecureRandom().nextBytes(auth);
        return new WebPushService.Subscription(
                "https://fcm.googleapis.com/fcm/send/" + UUID.randomUUID(),
                WebPushCrypto.encode(WebPushCrypto.encodePublicKey((ECPublicKey) WebPushCrypto.newKeyPair().getPublic())),
                WebPushCrypto.encode(auth));
    }
}
