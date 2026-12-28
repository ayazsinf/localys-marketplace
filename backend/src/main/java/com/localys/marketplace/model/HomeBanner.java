package com.localys.marketplace.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

/** An image in the home page slider. Shown while active and inside its optional period. */
@Getter
@Setter
@Entity
@Table(name = "home_banners")
public class HomeBanner extends AuditableEntity {

    @Column(name = "image_url", nullable = false, length = 500)
    private String imageUrl;

    /** Used as the image's alt text. */
    @Column(nullable = false, length = 120)
    private String title;

    /** A site path such as /products/12, or an http(s) address; null when the banner is not clickable. */
    @Column(name = "link_url", length = 500)
    private String linkUrl;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "starts_at")
    private OffsetDateTime startsAt;

    @Column(name = "ends_at")
    private OffsetDateTime endsAt;
}
