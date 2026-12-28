package com.localys.marketplace.controller;

import com.localys.marketplace.dto.ContactMessageDto;
import com.localys.marketplace.dto.PageResponse;
import com.localys.marketplace.model.CustomUserDetails;
import com.localys.marketplace.service.AdminContactService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/contact-messages")
@PreAuthorize("hasRole('ADMIN')")
public class AdminContactController {

    private final AdminContactService adminContactService;

    public AdminContactController(AdminContactService adminContactService) {
        this.adminContactService = adminContactService;
    }

    /** Newest first; {@code status} is OPEN (default), HANDLED or ALL. */
    @GetMapping
    public PageResponse<ContactMessageDto> list(
            @RequestParam(name = "status", defaultValue = "OPEN") AdminContactService.Status status,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size
    ) {
        return adminContactService.list(status, page, size);
    }

    @GetMapping("/open-count")
    public Map<String, Long> openCount() {
        return Map.of("count", adminContactService.countOpen());
    }

    @PostMapping("/{id}/handled")
    public ContactMessageDto markHandled(
            @AuthenticationPrincipal CustomUserDetails admin,
            @PathVariable("id") Long id
    ) {
        return adminContactService.markHandled(id, admin.getUserId());
    }

    @PostMapping("/{id}/reopen")
    public ContactMessageDto reopen(@PathVariable("id") Long id) {
        return adminContactService.reopen(id);
    }
}
