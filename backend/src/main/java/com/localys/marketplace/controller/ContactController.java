package com.localys.marketplace.controller;

import com.localys.marketplace.model.CustomUserDetails;
import com.localys.marketplace.service.ContactService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Open to visitors: a suspended user who can no longer sign in must still be able to write. */
@RestController
@RequestMapping("/api/contact")
public class ContactController {

    private final ContactService contactService;

    public ContactController(ContactService contactService) {
        this.contactService = contactService;
    }

    @PostMapping
    public ResponseEntity<Void> submit(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestBody ContactService.ContactRequest request
    ) {
        contactService.submit(request, principal != null ? principal.getUser() : null);
        return ResponseEntity.noContent().build();
    }
}
