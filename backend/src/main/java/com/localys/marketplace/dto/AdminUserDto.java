package com.localys.marketplace.dto;

import java.time.OffsetDateTime;

/** A user as admins see them in the user management list. */
public record AdminUserDto(
        Long id,
        String username,
        String email,
        String displayName,
        String role,
        OffsetDateTime createdAt,
        boolean emailVerified,
        OffsetDateTime suspendedAt,
        String suspensionReason,
        OffsetDateTime deletedAt,
        long activeListings,
        long reportsReceived
) {
}
