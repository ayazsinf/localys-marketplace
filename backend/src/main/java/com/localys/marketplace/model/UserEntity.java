package com.localys.marketplace.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.localys.marketplace.model.enums.USER_ROLE;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Entity
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
@Table(name = "users")
public class UserEntity extends AuditableEntity {


    @Column(name = "keycloak_id", nullable = false, unique = true, length = 64)
    private String keycloakId;

    @Column(length = 150)
    private String username;

    @Column(length = 254)
    private String email;

    @Column(name = "display_name", length = 200)
    private String displayName;

    @Column(length = 40)
    private String phone;


    @Column(nullable = false, length = 200)
    @JsonIgnore
    private String password;

    @Column(nullable = false)
    private boolean enabled = true;

    /**
     * Keycloak confirmed the email address the user currently has. Refreshed at every login,
     * and false once the user changes the address here.
     */
    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified;

    /** Their Stripe Connect account, where their sales are paid out. */
    @Column(name = "stripe_account_id", length = 100)
    private String stripeAccountId;

    /** Stripe finished checking the account and it can receive money. */
    @Column(name = "stripe_payouts_enabled", nullable = false)
    private boolean stripePayoutsEnabled;

    /** Away: their listings are hidden from search and cannot be bought or offered on. */
    @Column(name = "vacation_mode", nullable = false)
    private boolean vacationMode;

    /** Comma-separated {@link com.localys.marketplace.model.enums.EmailCategory} names the user does not want by email. */
    @Column(name = "email_opt_outs", length = 200)
    private String emailOptOuts;

    public boolean wantsEmail(com.localys.marketplace.model.enums.EmailCategory category) {
        return !com.localys.marketplace.model.enums.EmailCategory.parse(emailOptOuts).contains(category);
    }

    /** Shown on their listings and profile while away, e.g. "Back on 12 August". */
    @Column(name = "vacation_message", length = 300)
    private String vacationMessage;

    /** The user closed their account; the row is kept anonymised for orders, reviews and messages. */
    @Column(name = "deleted_at")
    private java.time.OffsetDateTime deletedAt;

    /** An admin suspended the account: the user cannot sign in and their listings are hidden. */
    @Column(name = "suspended_at")
    private java.time.OffsetDateTime suspendedAt;

    @Column(name = "suspension_reason", length = 500)
    private String suspensionReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "suspended_by")
    @JsonIgnore
    private UserEntity suspendedBy;

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public boolean isSuspended() {
        return suspendedAt != null;
    }

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private USER_ROLE role;

    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Address> addresses = new ArrayList<>();
}
