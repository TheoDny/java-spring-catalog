package com.catalog.seed;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.catalog.ProductImageRepository;
import com.catalog.catalog.ProductRepository;
import com.catalog.homepage.HomepageCarouselRepository;
import com.catalog.identity.AccountRepository;
import com.catalog.order.SaleOrderRepository;
import com.catalog.restock.RestockOrderRepository;
import com.catalog.support.AbstractPostgresIT;

class DemoSeedIT extends AbstractPostgresIT {

    @DynamicPropertySource
    static void enableSeed(DynamicPropertyRegistry registry) {
        registry.add("app.seed.demo", () -> "true");
        registry.add("app.seed.password", () -> "DemoPassword1!");
    }

    @Autowired
    private ProductRepository products;

    @Autowired
    private ProductImageRepository productImages;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private HomepageCarouselRepository carousel;

    @Autowired
    private SaleOrderRepository orders;

    @Autowired
    private RestockOrderRepository restocks;

    @Test
    @Transactional
    void seedsCatalogAccountsAndOrders() {
        assertThat(products.findBySkuIgnoreCase("DEMO-001")).isPresent();
        assertThat(products.count()).isGreaterThanOrEqualTo(27);
        assertThat(accounts.findByEmailIgnoreCase("customer@localhost.com")).isPresent();
        assertThat(accounts.findByEmailIgnoreCase("employee@localhost.com")).isPresent();
        assertThat(accounts.findByEmailIgnoreCase("manager@localhost.com")).isPresent();
        assertThat(carousel.findAll()).hasSizeGreaterThanOrEqualTo(3);
        var pulse = products.findBySkuIgnoreCase("DEMO-001").orElseThrow();
        var pulseImage = productImages.findByProductIdOrderBySortOrderAsc(pulse.getId()).getFirst();
        assertThat(pulseImage.getMedia().getContentType()).isEqualTo("image/jpeg");
        assertThat(pulseImage.getMedia().getByteSize()).isGreaterThan(20_000);
        assertThat(carousel.findAllByOrderBySortOrderAsc().getFirst().getMedia().getContentType())
                .isEqualTo("image/jpeg");
        assertThat(orders.count()).isGreaterThanOrEqualTo(7);
        assertThat(restocks.count()).isGreaterThanOrEqualTo(5);
    }
}
