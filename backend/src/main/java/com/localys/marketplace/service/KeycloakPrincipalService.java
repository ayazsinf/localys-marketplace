package com.localys.marketplace.service;

import com.localys.marketplace.exceptions.AccountException;
import com.localys.marketplace.model.CustomUserDetails;
import com.localys.marketplace.model.UserEntity;
import com.localys.marketplace.model.enums.USER_ROLE;
import com.localys.marketplace.repository.UserRepository;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class KeycloakPrincipalService {

    private final JwtDecoder jwtDecoder;
    private final UserRepository userRepository;
    private final AccountTokenService accountTokenService;

    public KeycloakPrincipalService(JwtDecoder jwtDecoder, UserRepository userRepository, AccountTokenService accountTokenService) {
        this.jwtDecoder = jwtDecoder;
        this.userRepository = userRepository;
        this.accountTokenService = accountTokenService;
    }

    @Transactional
    public CustomUserDetails authenticate(String token) {
        Jwt jwt = jwtDecoder.decode(token);
        List<SimpleGrantedAuthority> authorities = extractRoles(jwt).stream()
                .map(SimpleGrantedAuthority::new)
                .toList();
        UserEntity user = syncUser(jwt, authorities);
        return new CustomUserDetails(user, authorities);
    }

    private UserEntity syncUser(Jwt jwt, Collection<SimpleGrantedAuthority> authorities) {
        String subject = jwt.getSubject();
        String username = firstNonBlank(
                jwt.getClaimAsString("preferred_username"),
                jwt.getClaimAsString("email"),
                subject
        );

        UserEntity user = userRepository.findByKeycloakId(subject)
                .or(() -> userRepository.findByUsername(username))
                .orElseGet(UserEntity::new);

        // Checked before anything is synced: a suspended or closed account must not come back to life
        // with a token issued before the change.
        if (user.isDeleted()) {
            throw AccountException.deleted();
        }
        if (user.isSuspended()) {
            throw AccountException.suspended();
        }

        if (user.getKeycloakId() == null || user.getKeycloakId().isBlank() || user.getKeycloakId().startsWith("local_")) {
            user.setKeycloakId(subject);
        }
        boolean isNew = user.getId() == null;
        user.setUsername(username);
        // Profile fields come from the token only until the user edits them (PUT /api/users/me);
        // overwriting them on every request silently reverted those edits.
        if (isBlank(user.getEmail())) {
            user.setEmail(jwt.getClaimAsString("email"));
        }
        if (isBlank(user.getDisplayName())) {
            user.setDisplayName(firstNonBlank(jwt.getClaimAsString("name"), jwt.getClaimAsString("given_name")));
        }
        if (isBlank(user.getPhone())) {
            user.setPhone(jwt.getClaimAsString("phone_number"));
        }
        String tokenEmail = jwt.getClaimAsString("email");
        user.setEmailVerified(Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified"))
                && tokenEmail != null && tokenEmail.equalsIgnoreCase(user.getEmail()));
        if (user.getPassword() == null || user.getPassword().isBlank()) {
            user.setPassword("{keycloak}");
        }
        user.setRole(resolveDisplayRole(authorities));
        UserEntity saved = userRepository.save(user);
        if (isNew) {
            accountTokenService.sendWelcome(saved);
        }
        return saved;
    }

    private List<String> extractRoles(Jwt jwt) {
        Object realmAccess = jwt.getClaims().get("realm_access");
        if (!(realmAccess instanceof Map<?, ?> realmAccessMap)) {
            return List.of("ROLE_USER");
        }
        Object roles = realmAccessMap.get("roles");
        if (!(roles instanceof Collection<?> roleValues)) {
            return List.of("ROLE_USER");
        }
        List<String> mappedRoles = roleValues.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .map(this::normalizeRole)
                .distinct()
                .toList();
        return mappedRoles.isEmpty() ? List.of("ROLE_USER") : mappedRoles;
    }

    private String normalizeRole(String role) {
        return role.startsWith("ROLE_") ? role : "ROLE_" + role.toUpperCase();
    }

    private USER_ROLE resolveDisplayRole(Collection<SimpleGrantedAuthority> authorities) {
        Optional<String> admin = authorities.stream()
                .map(SimpleGrantedAuthority::getAuthority)
                .filter("ROLE_ADMIN"::equals)
                .findFirst();
        return admin.isPresent() ? USER_ROLE.ROLE_ADMIN : USER_ROLE.ROLE_USER;
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "";
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
