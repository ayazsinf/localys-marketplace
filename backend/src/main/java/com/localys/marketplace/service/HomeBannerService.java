package com.localys.marketplace.service;

import com.localys.marketplace.dto.HomeBannerDto;
import com.localys.marketplace.dto.HomeBannerRequest;
import com.localys.marketplace.model.HomeBanner;
import com.localys.marketplace.repository.HomeBannerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

/** The admin-managed image slider at the top of the home page. */
@Service
public class HomeBannerService {

    private static final int MAX_TITLE_LENGTH = 120;
    private static final int MAX_LINK_LENGTH = 500;

    private final HomeBannerRepository bannerRepository;
    private final MediaStorageService mediaStorageService;

    public HomeBannerService(HomeBannerRepository bannerRepository, MediaStorageService mediaStorageService) {
        this.bannerRepository = bannerRepository;
        this.mediaStorageService = mediaStorageService;
    }

    /** Banners visitors see now, in slider order. */
    @Transactional(readOnly = true)
    public List<HomeBannerDto> listLive() {
        return bannerRepository.findLive(OffsetDateTime.now()).stream().map(HomeBannerDto::from).toList();
    }

    @Transactional(readOnly = true)
    public List<HomeBannerDto> listAll() {
        return bannerRepository.findAllByOrderBySortOrderAscIdAsc().stream().map(HomeBannerDto::from).toList();
    }

    @Transactional
    public HomeBannerDto create(HomeBannerRequest request, MultipartFile image) {
        if (image == null || image.isEmpty()) {
            throw new IllegalArgumentException("Banner image is required");
        }
        HomeBanner banner = new HomeBanner();
        apply(banner, request);
        banner.setImageUrl(mediaStorageService.storeBannerImage(image));
        return HomeBannerDto.from(bannerRepository.save(banner));
    }

    /** Updates the fields; the image is replaced only when a new one is sent. */
    @Transactional
    public HomeBannerDto update(Long id, HomeBannerRequest request, MultipartFile image) {
        HomeBanner banner = find(id);
        apply(banner, request);
        if (image != null && !image.isEmpty()) {
            banner.setImageUrl(mediaStorageService.storeBannerImage(image));
        }
        return HomeBannerDto.from(banner);
    }

    @Transactional
    public void delete(Long id) {
        bannerRepository.delete(find(id));
    }

    private HomeBanner find(Long id) {
        return bannerRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("Banner not found"));
    }

    private void apply(HomeBanner banner, HomeBannerRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Banner title is required");
        }
        String title = request.title() == null ? "" : request.title().trim();
        if (title.isEmpty() || title.length() > MAX_TITLE_LENGTH) {
            throw new IllegalArgumentException("Banner title is required and limited to " + MAX_TITLE_LENGTH + " characters");
        }
        if (request.startsAt() != null && request.endsAt() != null && !request.startsAt().isBefore(request.endsAt())) {
            throw new IllegalArgumentException("Banner end must be after its start");
        }
        banner.setTitle(title);
        banner.setLinkUrl(normalizeLink(request.linkUrl()));
        banner.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        banner.setActive(request.active() == null || request.active());
        banner.setStartsAt(request.startsAt());
        banner.setEndsAt(request.endsAt());
    }

    /**
     * Accepts a site path ("/products/12") or an http(s) address. Anything else, such as a
     * javascript: link, is rejected since the link is rendered for every visitor.
     */
    private String normalizeLink(String link) {
        if (link == null || link.isBlank()) {
            return null;
        }
        String value = link.trim();
        if (value.length() > MAX_LINK_LENGTH) {
            throw new IllegalArgumentException("Banner link is limited to " + MAX_LINK_LENGTH + " characters");
        }
        if (value.startsWith("/") && !value.startsWith("//") && !value.contains("\\")) {
            return value;
        }
        try {
            URI uri = URI.create(value);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if ((scheme.equals("http") || scheme.equals("https")) && uri.getHost() != null) {
                return value;
            }
        } catch (IllegalArgumentException ignored) {
            // Falls through to the error below.
        }
        throw new IllegalArgumentException("Banner link must be a site path starting with / or an http(s) address");
    }
}
