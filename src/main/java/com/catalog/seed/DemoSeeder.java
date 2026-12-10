package com.catalog.seed;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.catalog.ProductRepository;
import com.catalog.config.AppProperties;

@Component
@Order(10)
@ConditionalOnProperty(prefix = "app.seed", name = "demo", havingValue = "true")
public class DemoSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoSeeder.class);

    private final AppProperties properties;
    private final ProductRepository products;
    private final DemoCatalogSeeder catalog;
    private final DemoCommerceSeeder commerce;

    public DemoSeeder(
            AppProperties properties,
            ProductRepository products,
            DemoCatalogSeeder catalog,
            DemoCommerceSeeder commerce) {
        this.properties = properties;
        this.products = products;
        this.catalog = catalog;
        this.commerce = commerce;
    }

    /**
     * Loads a one-shot local demo catalog when APP_SEED_DEMO=true and DEMO-001 is absent.
     */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String password = properties.seed().password();
        if (password == null || password.isBlank() || password.length() < 8) {
            log.warn("Demo seed skipped: APP_SEED_PASSWORD must be at least 8 characters");
            return;
        }
        if (products.findBySkuIgnoreCase("DEMO-001").isPresent()) {
            log.info("Demo seed skipped: DEMO-001 already exists");
            return;
        }
        seedNow();
    }

    void seedNow() {
        commerce.seed(catalog.seed());
        log.info(
                "Demo seed complete. Accounts: employee@localhost.com, manager@localhost.com, customer@localhost.com (password from APP_SEED_PASSWORD)");
    }
}
