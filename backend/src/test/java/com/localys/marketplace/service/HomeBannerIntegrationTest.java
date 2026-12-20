package com.localys.marketplace.service;

import com.localys.marketplace.dto.HomeBannerDto;
import com.localys.marketplace.dto.HomeBannerRequest;
import com.localys.marketplace.repository.HomeBannerRepository;
import com.localys.marketplace.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@TestPropertySource(properties = "app.media.upload-dir=target/test-uploads")
class HomeBannerIntegrationTest extends IntegrationTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

    @Autowired
    private HomeBannerService bannerService;
    @Autowired
    private HomeBannerRepository bannerRepository;

    @BeforeEach
    void setUp() {
        bannerRepository.deleteAll();
    }

    @Test
    void visitorsSeeActiveBannersInsideTheirPeriodInOrder() {
        OffsetDateTime now = OffsetDateTime.now();
        HomeBannerDto second = bannerService.create(request("Second", "/products/1", 2, true, null, null), image());
        HomeBannerDto first = bannerService.create(request("First", "https://example.com/sale", 1, true, now.minusDays(1), now.plusDays(1)), image());
        bannerService.create(request("Hidden", null, 0, false, null, null), image());
        bannerService.create(request("Upcoming", null, 0, true, now.plusDays(1), null), image());
        bannerService.create(request("Over", null, 0, true, null, now.minusMinutes(1)), image());

        assertThat(bannerService.listLive()).extracting(HomeBannerDto::title).containsExactly("First", "Second");
        assertThat(bannerService.listAll()).hasSize(5);

        assertThat(first.imageUrl()).startsWith("/uploads/banners/").endsWith(".png");
        assertThat(Files.exists(Path.of("target/test-uploads", first.imageUrl().substring("/uploads/".length())))).isTrue();
        assertThat(second.linkUrl()).isEqualTo("/products/1");
    }

    @Test
    void updatesKeepTheImageUnlessANewOneIsSent() {
        HomeBannerDto banner = bannerService.create(request("Spring sale", null, 0, true, null, null), image());

        HomeBannerDto renamed = bannerService.update(banner.id(), request("  Summer sale  ", "/", 3, false, null, null), null);
        assertThat(renamed.title()).isEqualTo("Summer sale");
        assertThat(renamed.imageUrl()).isEqualTo(banner.imageUrl());
        assertThat(renamed.active()).isFalse();
        assertThat(bannerService.listLive()).isEmpty();

        HomeBannerDto reimaged = bannerService.update(banner.id(), request("Summer sale", null, 3, true, null, null), image());
        assertThat(reimaged.imageUrl()).isNotEqualTo(banner.imageUrl());

        bannerService.delete(banner.id());
        assertThat(bannerService.listAll()).isEmpty();
        assertThatThrownBy(() -> bannerService.delete(banner.id())).hasMessage("Banner not found");
    }

    @Test
    void rejectsUnsafeLinksMissingFieldsAndNonImages() {
        assertThatThrownBy(() -> bannerService.create(request("Sale", "javascript:alert(1)", 0, true, null, null), image()))
                .hasMessageStartingWith("Banner link must be");
        assertThatThrownBy(() -> bannerService.create(request("Sale", "//evil.example", 0, true, null, null), image()))
                .hasMessageStartingWith("Banner link must be");
        assertThatThrownBy(() -> bannerService.create(request("  ", null, 0, true, null, null), image()))
                .hasMessageStartingWith("Banner title is required");
        assertThatThrownBy(() -> bannerService.create(request("Sale", null, 0, true, null, null), null))
                .hasMessage("Banner image is required");
        OffsetDateTime now = OffsetDateTime.now();
        assertThatThrownBy(() -> bannerService.create(request("Sale", null, 0, true, now, now.minusDays(1)), image()))
                .hasMessage("Banner end must be after its start");
        MockMultipartFile html = new MockMultipartFile("image", "x.png", "image/png", "<html>".getBytes());
        assertThatThrownBy(() -> bannerService.create(request("Sale", null, 0, true, null, null), html))
                .hasMessage("Only image uploads are allowed");
        assertThat(bannerService.listAll()).isEmpty();
    }

    private HomeBannerRequest request(String title, String link, int order, boolean active,
                                      OffsetDateTime startsAt, OffsetDateTime endsAt) {
        return new HomeBannerRequest(title, link, order, active, startsAt, endsAt);
    }

    private MockMultipartFile image() {
        return new MockMultipartFile("image", "banner.png", "image/png", PNG);
    }
}
