package com.localys.marketplace.service.push;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends pushes after the surrounding transaction commits (nothing is pushed for work that is rolled
 * back), on a background thread so slow push services never hold up a request.
 */
@Component
public class PushEventListener {

    private final WebPushService webPushService;

    public PushEventListener(WebPushService webPushService) {
        this.webPushService = webPushService;
    }

    @Async
    @TransactionalEventListener(fallbackExecution = true)
    public void onPush(PushEvent event) {
        webPushService.sendToUser(event.userId(), event.message());
    }
}
