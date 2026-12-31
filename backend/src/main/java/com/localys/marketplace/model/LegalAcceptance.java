package com.localys.marketplace.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

/** Kept as evidence of consent: who accepted which version of the terms, and when. */
@Getter
@Setter
@Entity
@Table(name = "legal_acceptances")
public class LegalAcceptance extends AuditableEntity {

    @Column(nullable = false, length = 50)
    private String username;

    @Column(nullable = false, length = 254)
    private String email;

    @Column(name = "terms_version", nullable = false, length = 20)
    private String termsVersion;

    @Column(name = "accepted_at", nullable = false)
    private OffsetDateTime acceptedAt;
}
