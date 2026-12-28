package com.localys.marketplace.controller;

import com.localys.marketplace.dto.HomeBannerDto;
import com.localys.marketplace.dto.HomeBannerRequest;
import com.localys.marketplace.service.HomeBannerService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** Admins manage the home page slider. Each request carries the fields as JSON plus an optional image file. */
@RestController
@RequestMapping("/api/admin/banners")
@PreAuthorize("hasRole('ADMIN')")
public class AdminHomeBannerController {

    private final HomeBannerService bannerService;

    public AdminHomeBannerController(HomeBannerService bannerService) {
        this.bannerService = bannerService;
    }

    /** Every banner, including inactive and scheduled ones. */
    @GetMapping
    public List<HomeBannerDto> list() {
        return bannerService.listAll();
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public HomeBannerDto create(
            @RequestPart("banner") HomeBannerRequest request,
            @RequestPart("image") MultipartFile image
    ) {
        return bannerService.create(request, image);
    }

    @PutMapping(path = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public HomeBannerDto update(
            @PathVariable("id") Long id,
            @RequestPart("banner") HomeBannerRequest request,
            @RequestPart(name = "image", required = false) MultipartFile image
    ) {
        return bannerService.update(id, request, image);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") Long id) {
        bannerService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
