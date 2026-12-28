package com.localys.marketplace.dto;

import java.time.OffsetDateTime;

/** The editable fields of a banner; the image is sent alongside as a file. */
public record HomeBannerRequest(
        String title,
        String linkUrl,
        Integer sortOrder,
        Boolean active,
        OffsetDateTime startsAt,
        OffsetDateTime endsAt
) {
}
