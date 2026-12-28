package com.localys.marketplace.service;

import com.localys.marketplace.model.UserEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.regex.Pattern;

/**
 * The public contact form: each message is stored, then emailed to the contact address (or to
 * every admin when none is configured). Rate limited per IP by {@code RateLimitFilter}.
 */
@Service
public class ContactService {

    private static final Logger log = LoggerFactory.getLogger(ContactService.class);
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final JdbcTemplate jdbc;
    private final EmailService emailService;
    private final AdminRecipientService adminRecipientService;
    private final String contactTo;

    public ContactService(
            JdbcTemplate jdbc,
            EmailService emailService,
            AdminRecipientService adminRecipientService,
            @Value("${app.contact.to:}") String contactTo
    ) {
        this.jdbc = jdbc;
        this.emailService = emailService;
        this.adminRecipientService = adminRecipientService;
        this.contactTo = contactTo == null ? "" : contactTo.trim();
    }

    public record ContactRequest(String name, String email, String subject, String message, String website) {}

    /**
     * @param sender the signed-in user, or null for a visitor
     */
    public void submit(ContactRequest request, UserEntity sender) {
        if (request == null) {
            throw new IllegalArgumentException("Invalid contact message");
        }
        // Honeypot: the field is hidden from people, so only bots fill it. Pretend it worked.
        if (request.website() != null && !request.website().isBlank()) {
            log.info("Contact form honeypot triggered; message dropped");
            return;
        }
        String name = required(request.name(), 100);
        String email = required(request.email(), 254);
        String subject = required(request.subject(), 150);
        String message = required(request.message(), 5000);
        if (!EMAIL.matcher(email).matches()) {
            throw new IllegalArgumentException("Invalid contact message");
        }
        if (message.length() < 10) {
            throw new IllegalArgumentException("Invalid contact message");
        }

        Long userId = sender == null ? null : sender.getId();
        jdbc.update("insert into contact_messages (name, email, subject, message, user_id) values (?, ?, ?, ?, ?)",
                name, email, subject, message, userId);

        String account = sender == null ? "-" : "#" + sender.getId() + " " + sender.getUsername();
        if (!contactTo.isEmpty()) {
            emailService.sendContactEmail(contactTo, name, email, account, subject, message);
        } else {
            for (UserEntity admin : adminRecipientService.findAdmins()) {
                emailService.sendContactEmail(admin.getEmail(), name, email, account, subject, message);
            }
        }
    }

    private static String required(String value, int maxLength) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty() || trimmed.length() > maxLength) {
            throw new IllegalArgumentException("Invalid contact message");
        }
        return trimmed;
    }
}
