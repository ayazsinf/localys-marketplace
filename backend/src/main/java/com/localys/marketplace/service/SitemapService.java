package com.localys.marketplace.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Builds sitemap.xml for search engines: the public pages, every live listing and the profiles of
 * sellers with live listings. Listing URLs carry the same slug the frontend uses (/products/12/red-bike).
 */
@Service
public class SitemapService {

    /** The sitemap protocol allows 50,000 URLs per file. */
    static final int MAX_LISTINGS = 45_000;
    static final int MAX_PROFILES = 4_000;

    private static final List<String> STATIC_PAGES = List.of(
            "/", "/categories", "/about", "/contact", "/legal/terms", "/legal/privacy", "/legal/cookies", "/legal/legal-notice");
    private static final Locale TURKISH = Locale.forLanguageTag("tr");
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    private static final long CACHE_MILLIS = 10 * 60 * 1000L;

    private final JdbcTemplate jdbc;
    private final String siteUrl;
    private volatile String cached;
    private volatile long cachedAt;

    public SitemapService(JdbcTemplate jdbc, @Value("${app.site-url:https://localys.shop}") String siteUrl) {
        this.jdbc = jdbc;
        this.siteUrl = siteUrl.replaceAll("/+$", "");
    }

    /** Rebuilt at most every ten minutes: crawlers may ask often and the listing query is large. */
    public String sitemap() {
        String current = cached;
        if (current == null || System.currentTimeMillis() - cachedAt > CACHE_MILLIS) {
            current = build();
            cached = current;
            cachedAt = System.currentTimeMillis();
        }
        return current;
    }

    String build() {
        StringBuilder xml = new StringBuilder(64 * 1024)
                .append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                .append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        for (String page : STATIC_PAGES) {
            url(xml, page, null, page.equals("/") ? "daily" : "monthly");
        }

        jdbc.query("""
                select p.id, p.name, greatest(p.updated_at, coalesce(p.listed_at, p.created_at)) as modified
                from products p
                join vendors v on v.id = p.vendor_id
                join users u on u.id = v.user_id
                where p.active = true
                  and p.removed_at is null
                  and p.expires_at > now()
                  and p.moderation_status = 'APPROVED'
                  and u.suspended_at is null
                  and u.deleted_at is null
                order by modified desc
                limit ?
                """, rs -> {
            String slug = slugify(rs.getString("name"));
            url(xml, "/products/" + rs.getLong("id") + "/" + (slug.isEmpty() ? "listing" : slug),
                    rs.getObject("modified", OffsetDateTime.class), "weekly");
        }, MAX_LISTINGS);

        jdbc.query("""
                select u.id, max(greatest(p.updated_at, coalesce(p.listed_at, p.created_at))) as modified
                from products p
                join vendors v on v.id = p.vendor_id
                join users u on u.id = v.user_id
                where p.active = true
                  and p.removed_at is null
                  and p.expires_at > now()
                  and p.moderation_status = 'APPROVED'
                  and u.suspended_at is null
                  and u.deleted_at is null
                group by u.id
                order by modified desc
                limit ?
                """, rs -> {
            url(xml, "/users/" + rs.getLong("id"), rs.getObject("modified", OffsetDateTime.class), "weekly");
        }, MAX_PROFILES);

        return xml.append("</urlset>\n").toString();
    }

    private void url(StringBuilder xml, String path, OffsetDateTime modified, String changeFrequency) {
        xml.append("  <url><loc>").append(escape(siteUrl + path)).append("</loc>");
        if (modified != null) {
            xml.append("<lastmod>").append(modified.withOffsetSameInstant(ZoneOffset.UTC).format(DATE)).append("</lastmod>");
        }
        xml.append("<changefreq>").append(changeFrequency).append("</changefreq></url>\n");
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }

    /** Must give the same result as slugify() in the frontend's seo.service.ts. */
    public static String slugify(String text) {
        if (text == null) {
            return "";
        }
        String lower = text.toLowerCase(TURKISH).replace('ı', 'i');
        String plain = MARKS.matcher(Normalizer.normalize(lower, Normalizer.Form.NFD)).replaceAll("")
                .replace("ß", "ss");
        String slug = NON_ALNUM.matcher(plain).replaceAll("-").replaceAll("^-+|-+$", "");
        if (slug.length() > 80) {
            slug = slug.substring(0, 80).replaceAll("-+$", "");
        }
        return slug;
    }
}
