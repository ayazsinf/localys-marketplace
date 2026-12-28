package com.localys.marketplace.controller;

import com.localys.marketplace.model.Address;
import com.localys.marketplace.model.CustomUserDetails;
import com.localys.marketplace.model.UserEntity;
import com.localys.marketplace.model.enums.AddressType;
import com.localys.marketplace.model.enums.EmailCategory;
import com.localys.marketplace.repository.AddressRepository;
import com.localys.marketplace.repository.UserRepository;
import com.localys.marketplace.service.AccountService;
import com.localys.marketplace.service.AccountTokenService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserRepository userRepository;
    private final AddressRepository addressRepository;
    private final AccountService accountService;
    private final AccountTokenService accountTokenService;

    public UserController(UserRepository userRepository, AddressRepository addressRepository,
                          AccountService accountService, AccountTokenService accountTokenService) {
        this.userRepository = userRepository;
        this.addressRepository = addressRepository;
        this.accountService = accountService;
        this.accountTokenService = accountTokenService;
    }

    /** Sends a new confirmation link to the address on the profile. */
    @PostMapping("/me/verification-email")
    public ResponseEntity<Void> resendVerificationEmail(@AuthenticationPrincipal CustomUserDetails principal) {
        if (principal == null) {
            return ResponseEntity.status(401).build();
        }
        accountTokenService.resendVerification(principal.getUserId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    @Transactional(readOnly = true)
    public ResponseEntity<UserProfileResponse> me(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        if (principal == null) {
            return ResponseEntity.status(401).build();
        }

        List<String> roles = principal.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .toList();
        List<AddressResponse> addresses = addressRepository.findByUser_Id(principal.getUserId()).stream()
                .map(AddressResponse::from)
                .toList();
        return ResponseEntity.ok(UserProfileResponse.from(principal.getUser(), roles, addresses));
    }

    @PutMapping("/me")
    @Transactional
    public ResponseEntity<UserProfileResponse> updateProfile(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestBody UserProfileUpdateRequest request
    ) {
        if (principal == null) {
            return ResponseEntity.status(401).build();
        }

        UserEntity user = userRepository.findById(principal.getUserId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "User not found"));

        if (request.displayName() != null) {
            user.setDisplayName(request.displayName().trim());
        }
        if (request.email() != null) {
            String email = request.email().trim();
            if (!email.equalsIgnoreCase(user.getEmail())) {
                // Keycloak verified the old address, not this one.
                user.setEmailVerified(false);
            }
            user.setEmail(email);
        }
        if (request.phone() != null) {
            user.setPhone(request.phone().trim());
        }

        UserEntity saved = userRepository.save(user);
        return ResponseEntity.ok(UserProfileResponse.from(saved));
    }

    /** A JSON file with everything the platform holds about the user (GDPR access and portability). */
    @GetMapping(value = "/me/export", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> exportData(@AuthenticationPrincipal CustomUserDetails principal) {
        if (principal == null) {
            return ResponseEntity.status(401).build();
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"localys-my-data.json\"")
                .body(accountService.exportData(principal.getUserId()));
    }

    /** Closes the account for good: listings go offline, personal data is erased, the login is removed. */
    @DeleteMapping("/me")
    public ResponseEntity<Void> deleteAccount(@AuthenticationPrincipal CustomUserDetails principal) {
        if (principal == null) {
            return ResponseEntity.status(401).build();
        }
        accountService.deleteAccount(principal.getUserId());
        return ResponseEntity.noContent().build();
    }

    /** Turns vacation mode on (with an optional message for buyers) or off. */
    @PutMapping("/me/vacation")
    @Transactional
    public ResponseEntity<UserProfileResponse> updateVacation(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestBody VacationRequest request
    ) {
        if (principal == null) {
            return ResponseEntity.status(401).build();
        }
        UserEntity user = userRepository.findById(principal.getUserId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "User not found"));
        String message = request.message() == null || request.message().isBlank() ? null : request.message().trim();
        if (message != null && message.length() > 300) {
            throw new IllegalArgumentException("Vacation message is too long");
        }
        user.setVacationMode(request.enabled());
        user.setVacationMessage(request.enabled() ? message : null);
        UserEntity saved = userRepository.save(user);
        List<AddressResponse> addresses = addressRepository.findByUser_Id(saved.getId()).stream()
                .map(AddressResponse::from)
                .toList();
        List<String> roles = principal.getAuthorities().stream().map(authority -> authority.getAuthority()).toList();
        return ResponseEntity.ok(UserProfileResponse.from(saved, roles, addresses));
    }

    /** Email categories, each true when the user wants those emails. */
    @GetMapping("/me/email-preferences")
    @Transactional(readOnly = true)
    public ResponseEntity<Map<EmailCategory, Boolean>> emailPreferences(@AuthenticationPrincipal CustomUserDetails principal) {
        if (principal == null) {
            return ResponseEntity.status(401).build();
        }
        UserEntity user = userRepository.findById(principal.getUserId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "User not found"));
        return ResponseEntity.ok(emailPreferences(user));
    }

    /** Categories missing from the body keep their current setting. */
    @PutMapping("/me/email-preferences")
    @Transactional
    public ResponseEntity<Map<EmailCategory, Boolean>> updateEmailPreferences(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestBody Map<String, Boolean> request
    ) {
        if (principal == null) {
            return ResponseEntity.status(401).build();
        }
        UserEntity user = userRepository.findById(principal.getUserId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "User not found"));
        Set<EmailCategory> optOuts = EmailCategory.parse(user.getEmailOptOuts());
        request.forEach((key, wanted) -> EmailCategory.parse(key).forEach(category -> {
            if (Boolean.FALSE.equals(wanted)) {
                optOuts.add(category);
            } else if (Boolean.TRUE.equals(wanted)) {
                optOuts.remove(category);
            }
        }));
        user.setEmailOptOuts(EmailCategory.format(optOuts));
        return ResponseEntity.ok(emailPreferences(userRepository.save(user)));
    }

    private Map<EmailCategory, Boolean> emailPreferences(UserEntity user) {
        Map<EmailCategory, Boolean> result = new EnumMap<>(EmailCategory.class);
        for (EmailCategory category : EmailCategory.values()) {
            result.put(category, user.wantsEmail(category));
        }
        return result;
    }

    @PostMapping("/me/addresses")
    @Transactional
    public ResponseEntity<AddressResponse> addAddress(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestBody AddressRequest request
    ) {
        if (principal == null) {
            return ResponseEntity.status(401).build();
        }

        UserEntity user = userRepository.findById(principal.getUserId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "User not found"));

        Address address = new Address();
        address.setUser(user);
        applyAddressRequest(address, request);
        normalizeDefaults(user, address);

        Address saved = addressRepository.save(address);
        return ResponseEntity.ok(AddressResponse.from(saved));
    }

    @PutMapping("/me/addresses/{id}")
    @Transactional
    public ResponseEntity<AddressResponse> updateAddress(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable("id") Long id,
            @RequestBody AddressRequest request
    ) {
        if (principal == null) {
            return ResponseEntity.status(401).build();
        }

        Address address = addressRepository.findByIdAndUser_Id(id, principal.getUserId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Address not found"));

        applyAddressRequest(address, request);
        normalizeDefaults(address.getUser(), address);

        Address saved = addressRepository.save(address);
        return ResponseEntity.ok(AddressResponse.from(saved));
    }

    @DeleteMapping("/me/addresses/{id}")
    @Transactional
    public ResponseEntity<Void> deleteAddress(
            @AuthenticationPrincipal CustomUserDetails principal,
            @PathVariable("id") Long id
    ) {
        if (principal == null) {
            return ResponseEntity.status(401).build();
        }

        Address address = addressRepository.findByIdAndUser_Id(id, principal.getUserId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Address not found"));

        addressRepository.delete(address);
        return ResponseEntity.noContent().build();
    }

    private void applyAddressRequest(Address address, AddressRequest request) {
        if (request.line1() == null || request.line1().isBlank()) {
            throw new ResponseStatusException(BAD_REQUEST, "line1 is required");
        }
        if (request.city() == null || request.city().isBlank()) {
            throw new ResponseStatusException(BAD_REQUEST, "city is required");
        }
        if (request.postalCode() == null || request.postalCode().isBlank()) {
            throw new ResponseStatusException(BAD_REQUEST, "postalCode is required");
        }

        address.setType(parseAddressType(request.type()));
        address.setLabel(request.label());
        address.setFullName(request.fullName());
        address.setPhone(request.phone());
        address.setLine1(request.line1());
        address.setLine2(request.line2());
        address.setCity(request.city());
        address.setPostalCode(request.postalCode());
        if (request.country() != null && !request.country().isBlank()) {
            address.setCountry(request.country().trim().toUpperCase());
        }
        address.setDefaultShipping(request.defaultShipping());
        address.setDefaultBilling(request.defaultBilling());
    }

    private AddressType parseAddressType(String raw) {
        if (raw == null || raw.isBlank()) {
            return AddressType.SHIPPING;
        }
        try {
            return AddressType.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(BAD_REQUEST, "Invalid address type");
        }
    }

    private void normalizeDefaults(UserEntity user, Address updated) {
        if (user.getAddresses() == null) {
            return;
        }
        Long updatedId = updated.getId();
        if (updated.isDefaultShipping()) {
            user.getAddresses().stream()
                    .filter(address -> updatedId == null || !address.getId().equals(updatedId))
                    .forEach(address -> address.setDefaultShipping(false));
        }
        if (updated.isDefaultBilling()) {
            user.getAddresses().stream()
                    .filter(address -> updatedId == null || !address.getId().equals(updatedId))
                    .forEach(address -> address.setDefaultBilling(false));
        }
    }

    public record UserProfileUpdateRequest(
            String displayName,
            String email,
            String phone
    ) {}

    public record VacationRequest(boolean enabled, String message) {}

    public record AddressRequest(
            String type,
            String label,
            String fullName,
            String phone,
            String line1,
            String line2,
            String city,
            String postalCode,
            String country,
            boolean defaultShipping,
            boolean defaultBilling
    ) {}

    public record AddressResponse(
            Long id,
            String type,
            String label,
            String fullName,
            String phone,
            String line1,
            String line2,
            String city,
            String postalCode,
            String country,
            boolean defaultShipping,
            boolean defaultBilling
    ) {
        public static AddressResponse from(Address address) {
            return new AddressResponse(
                    address.getId(),
                    address.getType() != null ? address.getType().name() : null,
                    address.getLabel(),
                    address.getFullName(),
                    address.getPhone(),
                    address.getLine1(),
                    address.getLine2(),
                    address.getCity(),
                    address.getPostalCode(),
                    address.getCountry(),
                    address.isDefaultShipping(),
                    address.isDefaultBilling()
            );
        }
    }

    public record UserProfileResponse(
            Long id,
            String username,
            String email,
            String displayName,
            String phone,
            String role,
            List<String> roles,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt,
            List<AddressResponse> addresses,
            boolean vacationMode,
            String vacationMessage,
            boolean emailVerified
    ) {
        public static UserProfileResponse from(UserEntity user) {
            String role = user.getRole() != null ? user.getRole().name() : null;
            return from(user, role == null ? List.of() : List.of(role));
        }

        public static UserProfileResponse from(UserEntity user, List<String> roles) {
            List<AddressResponse> addresses = user.getAddresses() == null
                    ? List.of()
                    : user.getAddresses().stream().map(AddressResponse::from).toList();
            return from(user, roles, addresses);
        }

        public static UserProfileResponse from(UserEntity user, List<String> roles, List<AddressResponse> addresses) {
            return new UserProfileResponse(
                    user.getId(),
                    user.getUsername(),
                    user.getEmail(),
                    user.getDisplayName(),
                    user.getPhone(),
                    user.getRole() != null ? user.getRole().name() : null,
                    roles,
                    user.getCreatedAt(),
                    user.getUpdatedAt(),
                    addresses,
                    user.isVacationMode(),
                    user.getVacationMessage(),
                    user.isEmailVerified()
            );
        }
    }
}
