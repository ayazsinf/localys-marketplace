package com.localys.marketplace.service;

import com.localys.marketplace.model.UserEntity;
import com.localys.marketplace.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ContactIntegrationTest extends IntegrationTest {

    @Autowired
    private ContactService contactService;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void messagesAreStoredWithTheSenderAccount() {
        UserEntity user = data.user("writer");
        String subject = "Question " + UUID.randomUUID();

        contactService.submit(new ContactService.ContactRequest(
                " Ada ", "ada@example.com", subject, "My account was suspended by mistake.", null), user);

        Map<String, Object> row = jdbc.queryForMap("select * from contact_messages where subject = ?", subject);
        assertThat(row).containsEntry("name", "Ada").containsEntry("email", "ada@example.com");
        assertThat(((Number) row.get("user_id")).longValue()).isEqualTo(user.getId());
    }

    @Test
    void invalidMessagesAreRefusedAndBotsAreSilentlyIgnored() {
        assertThatThrownBy(() -> contactService.submit(new ContactService.ContactRequest(
                "Ada", "not-an-email", "Hi", "A long enough message", null), null))
                .hasMessage("Invalid contact message");
        assertThatThrownBy(() -> contactService.submit(new ContactService.ContactRequest(
                "Ada", "ada@example.com", "Hi", "short", null), null))
                .hasMessage("Invalid contact message");

        String subject = "Bot " + UUID.randomUUID();
        contactService.submit(new ContactService.ContactRequest(
                "Bot", "bot@example.com", subject, "Buy cheap watches now!!!", "http://spam.example"), null);
        assertThat(jdbc.queryForObject("select count(*) from contact_messages where subject = ?", Integer.class, subject))
                .isZero();
    }
}
