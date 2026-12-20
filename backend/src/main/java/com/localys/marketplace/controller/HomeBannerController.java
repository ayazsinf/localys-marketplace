package com.localys.marketplace.controller;

import com.localys.marketplace.dto.HomeBannerDto;
import com.localys.marketplace.service.HomeBannerService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The home page slider, open to everyone. */
@RestController
@RequestMapping("/api/banners")
public class HomeBannerController {

    private final HomeBannerService bannerService;

    public HomeBannerController(HomeBannerService bannerService) {
        this.bannerService = bannerService;
    }

    @GetMapping
    public List<HomeBannerDto> live() {
        return bannerService.listLive();
    }
}
