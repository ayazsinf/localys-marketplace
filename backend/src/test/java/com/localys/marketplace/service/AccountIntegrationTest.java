package com.localys.marketplace.service;

import com.localys.marketplace.dto.AdminUserDto;
import com.localys.marketplace.dto.OrderCreateRequest;
import com.localys.marketplace.exceptions.AccountException;
import com.localys.marketplace.model.Address;
import com.localys.marketplace.model.Payment;
import com.localys.marketplace.model.Product;
import com.localys.marketplace.model.UserEntity;
import com.localys.marketplace.model.enums.ModerationStatus;
import com.localys.marketplace.model.enums.PaymentStatus;
import com.localys.marketplace.model.enums.USER_ROLE;
import com.localys.marketplace.repository.OfferRepository;
import com.localys.marketplace.repository.PaymentRepository;
import com.localys.marketplace.repository.ProductRepository;
import com.localys.marketplace.repository.UserRepository;
import com.localys.marketplace.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class AccountIntegrationTest extends IntegrationTest {

    @MockBean
    private KeycloakAdminService keycloakAdminService;

    @Autowired
    private AccountService accountService;
    @Autowired
    private AdminUserService adminUserService;
    @Autowired
    private FavoriteService favoriteService;
    @Autowired
    private OfferService offerService;
    @Autowired
    private CartService cartService;
    @Autowired
    private OrderService orderService;
    @Autowired
    private ProductSearchService searchService;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private OfferRepository offerRepository;
    @Autowired
    private PaymentRepository paymentRepository;
    @Autowired
    private JdbcTemplate jdbc;

    private UserEntity seller;
    private UserEntity buyer;
    private Product listing;
    private String keyword;

    @BeforeEach
    void setUp() {
        seller = data.user("seller");
        buyer = data.user("buyer");
        keyword = "lamp" + UUID.randomUUID().toString().substring(0, 8);
        listing = data.listing(data.vendor(seller), "100.00", 1);
        listing.setName("Lamp " + keyword);
        listing = productRepository.save(listing);
    }

    @Test
    void closingAnAccountErasesPersonalDataAndTakesListingsOffline() {
        data.address(seller);
        Product other = data.listing(data.vendor(buyer), "50.00", 1);
        favoriteService.addFavorite(seller.getId(), other.getId());
        Long offerId = offerService.make(buyer.getId(), listing.getId(), new BigDecimal("90")).id();

        accountService.deleteAccount(seller.getId());

        UserEntity closed = userRepository.findById(seller.getId()).orElseThrow();
        assertThat(closed.isDeleted()).isTrue();
        assertThat(closed.isEnabled()).isFalse();
        assertThat(closed.getEmail()).isNull();
        assertThat(closed.getPhone()).isNull();
        assertThat(closed.getUsername()).isEqualTo("deleted-user-" + seller.getId());
        assertThat(closed.getDisplayName()).isEqualTo("Deleted user");

        Product removed = productRepository.findById(listing.getId()).orElseThrow();
        assertThat(removed.isActive()).isFalse();
        assertThat(removed.getRemovedAt()).isNotNull();
        assertThat(search()).isEmpty();

        assertThat(offerRepository.findById(offerId).orElseThrow().getStatus().name()).isEqualTo("DECLINED");
        assertThat(count("select count(*) from favorites where user_id = ?", seller.getId())).isZero();
        assertThat(count("select count(*) from addresses where user_id = ?", seller.getId())).isZero();
        verify(keycloakAdminService).deleteUser(seller.getKeycloakId());

        assertThatThrownBy(() -> accountService.deleteAccount(seller.getId()))
                .isInstanceOf(AccountException.class)
                .hasMessageContaining("closed");
    }

    @Test
    void anAccountCannotBeClosedWhileASaleIsInProgress() {
        Address address = data.address(buyer);
        data.addToCart(buyer, listing, 1);
        Long orderId = orderService.createOrder(buyer.getId(), new OrderCreateRequest(
                List.of(listing.getId()), address.getId(), "mondial", "card")).id();
        Payment payment = data.payment(orderId, "cs_" + UUID.randomUUID());
        payment.setStatus(PaymentStatus.SUCCEEDED);
        paymentRepository.save(payment);
        orderService.markPaid(orderId);

        assertThatThrownBy(() -> accountService.deleteAccount(seller.getId()))
                .isInstanceOfSatisfying(AccountException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("ACCOUNT_HAS_OPEN_TRANSACTIONS"));
        assertThatThrownBy(() -> accountService.deleteAccount(buyer.getId()))
                .isInstanceOfSatisfying(AccountException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("ACCOUNT_HAS_OPEN_TRANSACTIONS"));
        assertThat(userRepository.findById(seller.getId()).orElseThrow().isDeleted()).isFalse();
        verify(keycloakAdminService, never()).deleteUser(anyString());
    }

    @Test
    void theExportHoldsTheUsersDataButNoPassword() {
        data.address(seller);

        Map<String, Object> export = accountService.exportData(seller.getId());

        @SuppressWarnings("unchecked")
        Map<String, Object> profile = (Map<String, Object>) export.get("profile");
        assertThat(profile).containsEntry("email", seller.getEmail()).doesNotContainKey("password");
        assertThat((List<?>) export.get("listings")).hasSize(1);
        assertThat((List<?>) export.get("addresses")).hasSize(1);
        assertThat(export).containsKeys("purchases", "sales", "messagesSent", "reviewsWritten", "favorites");
    }

    @Test
    void suspendingHidesListingsUntilTheSuspensionIsLifted() {
        UserEntity admin = admin();
        Long offerId = offerService.make(buyer.getId(), listing.getId(), new BigDecimal("90")).id();
        cartService.addItem(buyer.getId(), listing.getId(), 1);

        AdminUserDto dto = adminUserService.suspend(admin.getId(), seller.getId(), "Scam reports");

        assertThat(dto.suspendedAt()).isNotNull();
        assertThat(dto.suspensionReason()).isEqualTo("Scam reports");
        assertThat(search()).isEmpty();
        assertThat(productRepository.findPublicById(listing.getId(), ModerationStatus.APPROVED, OffsetDateTime.now())).isEmpty();
        assertThat(cartService.getActiveCart(buyer.getId()).items().get(0).availability()).isEqualTo("UNAVAILABLE");
        assertThat(offerRepository.findById(offerId).orElseThrow().getStatus().name()).isEqualTo("DECLINED");
        assertThat(userRepository.findById(seller.getId()).orElseThrow().isEnabled()).isFalse();
        verify(keycloakAdminService).setUserEnabled(seller.getKeycloakId(), false);

        adminUserService.unsuspend(seller.getId());

        assertThat(search()).containsExactly(listing.getId());
        assertThat(cartService.getActiveCart(buyer.getId()).items().get(0).availability()).isEqualTo("AVAILABLE");
        verify(keycloakAdminService).setUserEnabled(seller.getKeycloakId(), true);
    }

    @Test
    void adminsCannotSuspendThemselvesOrOtherAdminsAndMustGiveAReason() {
        UserEntity admin = admin();
        UserEntity otherAdmin = admin();

        assertThatThrownBy(() -> adminUserService.suspend(admin.getId(), seller.getId(), "  "))
                .isInstanceOfSatisfying(AccountException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("SUSPENSION_REASON_REQUIRED"));
        assertThatThrownBy(() -> adminUserService.suspend(admin.getId(), admin.getId(), "test"))
                .isInstanceOfSatisfying(AccountException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("CANNOT_SUSPEND_SELF"));
        assertThatThrownBy(() -> adminUserService.suspend(admin.getId(), otherAdmin.getId(), "test"))
                .isInstanceOfSatisfying(AccountException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("CANNOT_SUSPEND_ADMIN"));
    }

    @Test
    void adminsCanFindUsersByNameOrEmail() {
        assertThat(adminUserService.list(seller.getEmail().toUpperCase(), 0, 20).items())
                .extracting(AdminUserDto::id).containsExactly(seller.getId());
        assertThat(adminUserService.list(seller.getEmail(), 0, 20).items().get(0).activeListings()).isEqualTo(1);
    }

    private UserEntity admin() {
        UserEntity admin = data.user("admin");
        admin.setRole(USER_ROLE.ROLE_ADMIN);
        return userRepository.save(admin);
    }

    private List<Long> search() {
        return searchService.search(new ProductSearchService.Criteria(
                        keyword, null, null, null, null, 0, 10, null, List.of(), null, null))
                .getContent().stream().map(Product::getId).toList();
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }
}
