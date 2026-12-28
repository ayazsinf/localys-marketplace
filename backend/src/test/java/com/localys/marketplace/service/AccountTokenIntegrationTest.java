package com.localys.marketplace.service;

import com.localys.marketplace.model.UserEntity;
import com.localys.marketplace.repository.UserRepository;
import com.localys.marketplace.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@TestPropertySource(properties = {
        "app.mail.enabled=true",
        "app.public-url=https://localys.test"
})
class AccountTokenIntegrationTest extends IntegrationTest {

    private static final Pattern TOKEN = Pattern.compile("https://localys\\.test(/[a-z-]+)\\?token=([A-Za-z0-9_-]+)");

    @MockBean
    private MailDispatcher mailDispatcher;
    @MockBean
    private KeycloakAdminService keycloakAdminService;

    @Autowired
    private AccountTokenService tokenService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private JdbcTemplate jdbc;

    private UserEntity user;

    @BeforeEach
    void setUp() {
        user = data.user("alice");
        clearInvocations(mailDispatcher, keycloakAdminService);
    }

    @Test
    void aResetLinkSetsANewPasswordOnce() {
        tokenService.requestPasswordReset(user.getEmail().toUpperCase());

        String body = lastEmailTo(user.getEmail());
        assertThat(body).contains(user.getUsername());
        String token = token(body, "/reset-password");

        tokenService.resetPassword(token, "New-pass1");
        verify(keycloakAdminService).resetPassword(user.getKeycloakId(), "New-pass1");

        assertThatThrownBy(() -> tokenService.resetPassword(token, "Other-pass1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid or expired link");
        verify(keycloakAdminService, times(1)).resetPassword(anyString(), anyString());
    }

    @Test
    void theUsernameWorksTooAndUnknownAccountsGetNothing() {
        tokenService.requestPasswordReset(user.getUsername());
        verify(mailDispatcher).send(anyString(), eq(user.getEmail()), anyString(), anyString());

        clearInvocations(mailDispatcher);
        tokenService.requestPasswordReset("nobody-" + user.getId() + "@test.local");
        tokenService.requestPasswordReset("   ");
        verifyNoInteractions(mailDispatcher);
    }

    @Test
    void onlyTheNewestResetLinkWorks() {
        tokenService.requestPasswordReset(user.getUsername());
        String first = token(lastEmailTo(user.getEmail()), "/reset-password");
        tokenService.requestPasswordReset(user.getUsername());
        String second = token(lastEmailTo(user.getEmail()), "/reset-password");

        assertThatThrownBy(() -> tokenService.resetPassword(first, "New-pass1"))
                .hasMessage("Invalid or expired link");
        tokenService.resetPassword(second, "New-pass1");
        verify(keycloakAdminService).resetPassword(user.getKeycloakId(), "New-pass1");
    }

    @Test
    void anExpiredResetLinkIsRefused() {
        tokenService.requestPasswordReset(user.getUsername());
        String token = token(lastEmailTo(user.getEmail()), "/reset-password");
        jdbc.update("update account_tokens set expires_at = ? where user_id = ?",
                OffsetDateTime.now().minusMinutes(1), user.getId());

        assertThatThrownBy(() -> tokenService.resetPassword(token, "New-pass1"))
                .hasMessage("Invalid or expired link");
        verify(keycloakAdminService, never()).resetPassword(anyString(), anyString());
    }

    @Test
    void suspendedAccountsCannotResetTheirPassword() {
        tokenService.requestPasswordReset(user.getUsername());
        String token = token(lastEmailTo(user.getEmail()), "/reset-password");

        user = userRepository.findById(user.getId()).orElseThrow();
        user.setSuspendedAt(OffsetDateTime.now());
        userRepository.save(user);
        clearInvocations(mailDispatcher);

        assertThatThrownBy(() -> tokenService.resetPassword(token, "New-pass1"))
                .hasMessage("Invalid or expired link");
        tokenService.requestPasswordReset(user.getUsername());
        verifyNoInteractions(mailDispatcher);
    }

    @Test
    void theWelcomeEmailCarriesAVerificationLinkThatConfirmsTheAddress() {
        tokenService.sendWelcome(user);
        String token = token(lastEmailTo(user.getEmail()), "/verify-email");

        tokenService.verifyEmail(token);

        verify(keycloakAdminService).markEmailVerified(user.getKeycloakId(), user.getEmail());
        assertThat(userRepository.findById(user.getId()).orElseThrow().isEmailVerified()).isTrue();
        assertThatThrownBy(() -> tokenService.resendVerification(user.getId()))
                .hasMessage("Email already verified");
    }

    @Test
    void aLinkSentToAnOldAddressNoLongerVerifies() {
        tokenService.resendVerification(user.getId());
        String token = token(lastEmailTo(user.getEmail()), "/verify-email");

        user = userRepository.findById(user.getId()).orElseThrow();
        user.setEmail("changed-" + user.getId() + "@test.local");
        userRepository.save(user);

        assertThatThrownBy(() -> tokenService.verifyEmail(token))
                .hasMessage("Invalid or expired link");
        verify(keycloakAdminService, never()).markEmailVerified(anyString(), anyString());
    }

    @Test
    void verificationAndResetLinksAreNotInterchangeable() {
        tokenService.resendVerification(user.getId());
        String verifyToken = token(lastEmailTo(user.getEmail()), "/verify-email");

        assertThatThrownBy(() -> tokenService.resetPassword(verifyToken, "New-pass1"))
                .hasMessage("Invalid or expired link");
        assertThatThrownBy(() -> tokenService.verifyEmail("not-a-token"))
                .hasMessage("Invalid or expired link");
    }

    @Test
    void onlyAHashOfTheTokenIsStored() {
        tokenService.requestPasswordReset(user.getUsername());
        String token = token(lastEmailTo(user.getEmail()), "/reset-password");

        List<String> stored = jdbc.queryForList(
                "select token_hash from account_tokens where user_id = ?", String.class, user.getId());
        assertThat(stored).containsExactly(AccountTokenService.hash(token));
    }

    private String lastEmailTo(String email) {
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(mailDispatcher, org.mockito.Mockito.atLeastOnce()).send(anyString(), eq(email), anyString(), body.capture());
        return body.getValue();
    }

    private static String token(String body, String path) {
        Matcher matcher = TOKEN.matcher(body);
        assertThat(matcher.find()).as("link in: %s", body).isTrue();
        assertThat(matcher.group(1)).isEqualTo(path);
        return matcher.group(2);
    }
}
