package com.localys.marketplace.dto;

import java.time.OffsetDateTime;

/** A contact form message as admins see it in their inbox. */
public record ContactMessageDto(
        Long id,
        String name,
        String email,
        String subject,
        String message,
        Long userId,
        String username,
        OffsetDateTime createdAt,
        OffsetDateTime handledAt,
        String handledBy
) {}
