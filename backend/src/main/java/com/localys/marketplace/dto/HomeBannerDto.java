package com.localys.marketplace.dto;

import com.localys.marketplace.model.HomeBanner;

import java.time.OffsetDateTime;

public record HomeBannerDto(
        Long id,
        String imageUrl,
        String title,
        String linkUrl,
        int sortOrder,
        boolean active,
        OffsetDateTime startsAt,
        OffsetDateTime endsAt
) {
    public static HomeBannerDto from(HomeBanner banner) {
        return new HomeBannerDto(
                banner.getId(),
                banner.getImageUrl(),
                banner.getTitle(),
                banner.getLinkUrl(),
                banner.getSortOrder(),
                banner.isActive(),
                banner.getStartsAt(),
                banner.getEndsAt()
        );
    }
}
