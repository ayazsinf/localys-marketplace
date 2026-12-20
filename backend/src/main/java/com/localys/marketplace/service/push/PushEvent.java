package com.localys.marketplace.service.push;

/** Published when something should reach the user's devices; sent once the transaction commits. */
public record PushEvent(Long userId, WebPushService.Message message) {}
