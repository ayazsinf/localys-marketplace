package com.localys.marketplace.service;

import com.localys.marketplace.dto.RegisterUserRequest;
import com.localys.marketplace.exceptions.UserAlreadyExistsException;
import com.localys.marketplace.model.LegalAcceptance;
import com.localys.marketplace.repository.LegalAcceptanceRepository;
import com.localys.marketplace.support.IntegrationTest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

class RegisterConsentIntegrationTest extends IntegrationTest {

    @MockBean
    private KeycloakAdminService keycloakAdminService;
    @MockBean
    private KeycloakTokenService keycloakTokenService;
    @MockBean
    private MailDispatcher mailDispatcher;

    @Autowired
    private AuthService authService;
    @Autowired
    private LegalAcceptanceRepository legalAcceptanceRepository;
    @Autowired
    private Validator validator;

    @Test
    void signUpIsRefusedWithoutAcceptingTheTerms() {
        assertThat(messages(request("bob", null))).contains("You must accept the terms of use.");
        assertThat(messages(request("bob", false))).contains("You must accept the terms of use.");
        assertThat(messages(request("bob", true))).isEmpty();
    }

    @Test
    void theAcceptanceIsRecordedWithTheTermsVersion() {
        when(keycloakTokenService.login("carol", "Secret-pass1"))
                .thenReturn(new KeycloakTokenService.TokenResponse("access", "refresh", 900L, 604800L));

        authService.register(request("carol", true));

        List<LegalAcceptance> saved = legalAcceptanceRepository.findByUsername("carol");
        assertThat(saved).hasSize(1);
        assertThat(saved.get(0).getEmail()).isEqualTo("carol@example.com");
        assertThat(saved.get(0).getTermsVersion()).isEqualTo("2026-12-31");
        assertThat(saved.get(0).getAcceptedAt()).isNotNull();
    }

    @Test
    void aRefusedSignUpLeavesNoAcceptanceBehind() {
        doThrow(new UserAlreadyExistsException("Username or email already exists"))
                .when(keycloakAdminService).createUser(any());

        assertThatThrownBy(() -> authService.register(request("dave", true)))
                .isInstanceOf(UserAlreadyExistsException.class);
        assertThat(legalAcceptanceRepository.findByUsername("dave")).isEmpty();
    }

    private RegisterUserRequest request(String username, Boolean acceptTerms) {
        return new RegisterUserRequest(username, username + "@example.com", "Secret-pass1", null,
                acceptTerms, "2026-12-31");
    }

    private List<String> messages(RegisterUserRequest request) {
        Set<ConstraintViolation<RegisterUserRequest>> violations = validator.validate(request);
        return violations.stream().map(ConstraintViolation::getMessage).toList();
    }
}
