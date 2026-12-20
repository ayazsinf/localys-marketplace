package com.localys.marketplace.service;

import com.localys.marketplace.dto.ContactMessageDto;
import com.localys.marketplace.model.UserEntity;
import com.localys.marketplace.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ContactIntegrationTest extends IntegrationTest {

    @Autowired
    private ContactService contactService;
    @Autowired
    private AdminContactService adminContactService;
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
    void adminsWorkThroughTheInbox() {
        UserEntity admin = data.user("inbox-admin");
        String subject = "Inbox " + UUID.randomUUID();
        contactService.submit(new ContactService.ContactRequest(
                "Ada", "ada@example.com", subject, "Where is my parcel please?", null), null);
        Long id = jdbc.queryForObject("select id from contact_messages where subject = ?", Long.class, subject);

        assertThat(adminContactService.list(AdminContactService.Status.OPEN, 0, 100).items())
                .anySatisfy(m -> assertThat(m.id()).isEqualTo(id));

        ContactMessageDto handled = adminContactService.markHandled(id, admin.getId());
        assertThat(handled.handledAt()).isNotNull();
        assertThat(handled.handledBy()).isEqualTo(admin.getUsername());
        assertThat(adminContactService.list(AdminContactService.Status.OPEN, 0, 100).items())
                .noneSatisfy(m -> assertThat(m.id()).isEqualTo(id));
        assertThat(adminContactService.list(AdminContactService.Status.HANDLED, 0, 100).items())
                .anySatisfy(m -> assertThat(m.id()).isEqualTo(id));

        assertThat(adminContactService.reopen(id).handledAt()).isNull();
        assertThatThrownBy(() -> adminContactService.reopen(-1L)).isInstanceOf(ResponseStatusException.class);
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
