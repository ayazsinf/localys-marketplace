package com.localys.marketplace.service;

import com.localys.marketplace.dto.ContactMessageDto;
import com.localys.marketplace.dto.PageResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;

import static org.springframework.http.HttpStatus.NOT_FOUND;

/** The admin inbox for the contact form: list messages and mark them handled or open again. */
@Service
public class AdminContactService {

    public enum Status { OPEN, HANDLED, ALL }

    private static final String SELECT = """
            select c.id, c.name, c.email, c.subject, c.message, c.user_id, u.username,
                   c.created_at, c.handled_at, h.username as handled_by
            from contact_messages c
            left join users u on u.id = c.user_id
            left join users h on h.id = c.handled_by
            """;

    private static final RowMapper<ContactMessageDto> MAPPER = (rs, i) -> new ContactMessageDto(
            rs.getLong("id"),
            rs.getString("name"),
            rs.getString("email"),
            rs.getString("subject"),
            rs.getString("message"),
            rs.getObject("user_id", Long.class),
            rs.getString("username"),
            rs.getObject("created_at", OffsetDateTime.class),
            rs.getObject("handled_at", OffsetDateTime.class),
            rs.getString("handled_by")
    );

    private final JdbcTemplate jdbc;

    public AdminContactService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public PageResponse<ContactMessageDto> list(Status status, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String where = switch (status == null ? Status.OPEN : status) {
            case OPEN -> " where c.handled_at is null";
            case HANDLED -> " where c.handled_at is not null";
            case ALL -> "";
        };
        Long total = jdbc.queryForObject("select count(*) from contact_messages c" + where, Long.class);
        long totalElements = total == null ? 0 : total;
        List<ContactMessageDto> items = jdbc.query(
                SELECT + where + " order by c.created_at desc, c.id desc limit ? offset ?",
                MAPPER, safeSize, (long) safePage * safeSize);
        int totalPages = (int) ((totalElements + safeSize - 1) / safeSize);
        return new PageResponse<>(items, safePage, safeSize, totalElements, totalPages);
    }

    public long countOpen() {
        Long count = jdbc.queryForObject("select count(*) from contact_messages where handled_at is null", Long.class);
        return count == null ? 0 : count;
    }

    public ContactMessageDto markHandled(Long id, Long adminId) {
        int updated = jdbc.update("""
                update contact_messages
                set handled_at = coalesce(handled_at, now()), handled_by = coalesce(handled_by, ?)
                where id = ?
                """, adminId, id);
        return reload(id, updated);
    }

    public ContactMessageDto reopen(Long id) {
        int updated = jdbc.update("update contact_messages set handled_at = null, handled_by = null where id = ?", id);
        return reload(id, updated);
    }

    private ContactMessageDto reload(Long id, int updated) {
        if (updated == 0) {
            throw new ResponseStatusException(NOT_FOUND, "Contact message not found");
        }
        return jdbc.queryForObject(SELECT + " where c.id = ?", MAPPER, id);
    }
}
