package com.localys.marketplace.controller;

import com.localys.marketplace.dto.MessageDto;
import com.localys.marketplace.dto.SendMessageRequest;
import com.localys.marketplace.dto.TypingRequest;
import com.localys.marketplace.model.CustomUserDetails;
import com.localys.marketplace.service.MessageService;
import com.localys.marketplace.service.RateLimitService;
import java.time.Duration;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Controller;

import java.security.Principal;

@Controller
public class MessageWebSocketController {

    private final MessageService messageService;
    private final RateLimitService rateLimitService;

    public MessageWebSocketController(MessageService messageService, RateLimitService rateLimitService) {
        this.messageService = messageService;
        this.rateLimitService = rateLimitService;
    }

    @MessageMapping("/messages.send")
    public MessageDto sendMessage(@Payload SendMessageRequest request, Principal principal) {
        CustomUserDetails userDetails = resolveUser(principal);
        // Same bucket as the REST endpoint (see RateLimitFilter), so switching transport does not double the limit.
        if (rateLimitService.tryAcquire("messages:user:" + userDetails.getUserId(), 30, Duration.ofMinutes(1)) > 0) {
            throw new IllegalArgumentException("Too many messages");
        }
        return messageService.sendMessage(
                userDetails.getUserId(),
                request.conversationId(),
                request.recipientId(),
                request.body()
        );
    }

    @MessageMapping("/conversations.typing")
    public void typing(@Payload TypingRequest request, Principal principal) {
        messageService.announceTyping(resolveUser(principal).getUserId(), request.conversationId());
    }

    private CustomUserDetails resolveUser(Principal principal) {
        if (principal instanceof org.springframework.security.authentication.UsernamePasswordAuthenticationToken token
                && token.getPrincipal() instanceof CustomUserDetails details) {
            return details;
        }
        throw new RuntimeException("Authenticated user not found.");
    }
}
