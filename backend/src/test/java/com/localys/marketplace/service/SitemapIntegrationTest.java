package com.localys.marketplace.service;

import com.localys.marketplace.model.Product;
import com.localys.marketplace.model.UserEntity;
import com.localys.marketplace.model.Vendor;
import com.localys.marketplace.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

class SitemapIntegrationTest extends IntegrationTest {

    @Autowired
    private SitemapService sitemapService;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void listsLiveListingsWithTheirSlugAndLeavesOutTheRest() {
        UserEntity seller = data.user("sitemap-seller");
        Vendor vendor = data.vendor(seller);
        Product live = data.listing(vendor, "10.00", 1);
        jdbc.update("update products set name = ? where id = ?", "Vélo de course <Rouge> 54 cm!", live.getId());
        Product removed = data.listing(vendor, "10.00", 1);
        jdbc.update("update products set removed_at = now() where id = ?", removed.getId());

        UserEntity suspended = data.user("sitemap-suspended");
        Product hidden = data.listing(data.vendor(suspended), "10.00", 1);
        jdbc.update("update users set suspended_at = now() where id = ?", suspended.getId());

        String xml = sitemapService.build();

        assertThat(xml).startsWith("<?xml").contains("<loc>https://localys.shop/</loc>")
                .contains("<loc>https://localys.shop/legal/privacy</loc>")
                .contains("<loc>https://localys.shop/products/" + live.getId() + "/velo-de-course-rouge-54-cm</loc>")
                .contains("<loc>https://localys.shop/users/" + seller.getId() + "</loc>")
                .doesNotContain("/products/" + removed.getId() + "/")
                .doesNotContain("/products/" + hidden.getId() + "/")
                .doesNotContain("/users/" + suspended.getId() + "<");
    }

    @Test
    void slugsMatchTheFrontend() {
        assertThat(SitemapService.slugify("Vélo de course <Peugeot> 54 cm!")).isEqualTo("velo-de-course-peugeot-54-cm");
        assertThat(SitemapService.slugify("İSTANBUL'da Işıklı Çanta")).isEqualTo("istanbul-da-isikli-canta");
        assertThat(SitemapService.slugify("Straße  -- ")).isEqualTo("strasse");
        assertThat(SitemapService.slugify("!!!")).isEmpty();
        assertThat(SitemapService.slugify(null)).isEmpty();
    }
}
