package com.localys.marketplace.controller;

import com.localys.marketplace.dto.AdminUserDto;
import com.localys.marketplace.dto.PageResponse;
import com.localys.marketplace.model.CustomUserDetails;
import com.localys.marketplace.service.AdminUserService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    /** Newest first; {@code q} matches the username, email or display name. */
    @GetMapping
    public PageResponse<AdminUserDto> list(
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size
    ) {
        return adminUserService.list(query, page, size);
    }

    @PostMapping("/{id}/suspend")
    public AdminUserDto suspend(
            @AuthenticationPrincipal CustomUserDetails admin,
            @PathVariable("id") Long id,
            @RequestBody SuspendRequest request
    ) {
        return adminUserService.suspend(admin.getUserId(), id, request != null ? request.reason() : null);
    }

    @PostMapping("/{id}/unsuspend")
    public AdminUserDto unsuspend(@PathVariable("id") Long id) {
        return adminUserService.unsuspend(id);
    }

    public record SuspendRequest(String reason) {}
}
