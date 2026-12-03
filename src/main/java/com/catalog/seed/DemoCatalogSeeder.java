package com.catalog.seed;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.catalog.catalog.Category;
import com.catalog.catalog.CategoryRepository;
import com.catalog.catalog.Product;
import com.catalog.catalog.ProductImage;
import com.catalog.catalog.ProductImageRepository;
import com.catalog.catalog.ProductRepository;
import com.catalog.catalog.VatRate;
import com.catalog.catalog.VatRateRepository;
import com.catalog.common.HtmlPlainText;
import com.catalog.common.Slugify;
import com.catalog.homepage.HomepageCarouselItem;
import com.catalog.homepage.HomepageCarouselRepository;
import com.catalog.homepage.HomepageSelectionItem;
import com.catalog.homepage.HomepageSelectionRepository;
import com.catalog.homepage.HomepageSettings;
import com.catalog.homepage.HomepageSettingsRepository;
import com.catalog.storage.Media;
import com.catalog.supplier.ProductSupplier;
import com.catalog.supplier.ProductSupplierId;
import com.catalog.supplier.ProductSupplierRepository;
import com.catalog.supplier.Supplier;
import com.catalog.supplier.SupplierRepository;

@Component
@ConditionalOnProperty(prefix = "app.seed", name = "demo", havingValue = "true")
class DemoCatalogSeeder {

    private final VatRateRepository vatRates;
    private final CategoryRepository categories;
    private final ProductRepository products;
    private final ProductImageRepository productImages;
    private final SupplierRepository suppliers;
    private final ProductSupplierRepository productSuppliers;
    private final HomepageSettingsRepository homepageSettings;
    private final HomepageCarouselRepository homepageCarousel;
    private final HomepageSelectionRepository homepageSelections;
    private final DemoMediaFactory images;

    DemoCatalogSeeder(
            VatRateRepository vatRates,
            CategoryRepository categories,
            ProductRepository products,
            ProductImageRepository productImages,
            SupplierRepository suppliers,
            ProductSupplierRepository productSuppliers,
            HomepageSettingsRepository homepageSettings,
            HomepageCarouselRepository homepageCarousel,
            HomepageSelectionRepository homepageSelections,
            DemoMediaFactory images) {
        this.vatRates = vatRates;
        this.categories = categories;
        this.products = products;
        this.productImages = productImages;
        this.suppliers = suppliers;
        this.productSuppliers = productSuppliers;
        this.homepageSettings = homepageSettings;
        this.homepageCarousel = homepageCarousel;
        this.homepageSelections = homepageSelections;
        this.images = images;
    }

    /**
     * Seeds VAT, category tree, products, suppliers, images, and homepage merchandising.
     */
    CatalogData seed() {
        Map<String, VatRate> vat = seedVat();
        Map<String, Category> leaves = seedCategories();
        List<Supplier> supplierList = seedSuppliers();
        Map<String, Product> productMap = seedProducts(vat, leaves, supplierList);
        seedHomepage(leaves, productMap);
        return new CatalogData(productMap, supplierList);
    }

    private Map<String, VatRate> seedVat() {
        Map<String, VatRate> map = new HashMap<>();
        map.put("standard", vat("Standard", "20.00", true));
        map.put("reduced", vat("Reduced", "5.50", true));
        map.put("legacy", vat("Legacy zero", "0.00", false));
        return map;
    }

    private VatRate vat(String name, String percentage, boolean active) {
        VatRate rate = new VatRate();
        rate.setName(name);
        rate.setPercentage(new BigDecimal(percentage));
        rate.setActive(active);
        return vatRates.save(rate);
    }

    private Map<String, Category> seedCategories() {
        Category audio = category(null, "Audio", "Hi-fi and portable");
        Category headphones = category(audio, "Headphones", "On and in ear");
        Category speakers = category(audio, "Speakers", "Home and portable");
        Category photo = category(null, "Photo", "Cameras and glass");
        Category cameras = category(photo, "Cameras", "Bodies");
        Category accessories = category(photo, "Accessories", "Add-ons");
        Category home = category(null, "Home", "Everyday living");
        Category lighting = category(home, "Lighting", "Desk lamps");
        Category kitchen = category(home, "Kitchen", "Small appliances");
        Map<String, Category> leaves = new HashMap<>();
        leaves.put("over-ear", category(headphones, "Over-ear", "Full size"));
        leaves.put("in-ear", category(headphones, "In-ear", "Portable buds"));
        leaves.put("bluetooth", category(speakers, "Bluetooth", "Wireless"));
        leaves.put("compact", category(cameras, "Compact", "Point and shoot"));
        leaves.put("mirrorless", category(cameras, "Mirrorless", "ILC bodies"));
        leaves.put("lenses", category(accessories, "Lenses", "Prime and zoom"));
        leaves.put("desk", category(lighting, "Desk", "Work lamps"));
        leaves.put("small-appliances", category(kitchen, "Small appliances", "Countertop"));
        return leaves;
    }

    private Category category(Category parent, String name, String description) {
        Category category = new Category();
        category.setParent(parent);
        category.setLevel(parent == null ? (short) 1 : (short) (parent.getLevel() + 1));
        category.setName(name);
        category.setSlug(Slugify.fromName(name));
        category.setDescription(description);
        return categories.save(category);
    }

    private List<Supplier> seedSuppliers() {
        return List.of(
                supplier("Helio Distribution", "EU wholesale for audio and photo."),
                supplier("Atlas Wholesale", "General merchandising partner."),
                supplier("Nord Parts", "Nord-branded accessories and glass."));
    }

    private Supplier supplier(String name, String description) {
        Supplier row = new Supplier();
        row.setName(name);
        row.setDescription(description);
        return suppliers.save(row);
    }

    private Map<String, Product> seedProducts(
            Map<String, VatRate> vat,
            Map<String, Category> leaves,
            List<Supplier> supplierList) {
        Supplier helio = supplierList.get(0);
        Supplier atlas = supplierList.get(1);
        Supplier nord = supplierList.get(2);
        List<ProductSpec> specs = List.of(
                spec("DEMO-001", "Nord Pulse Over-Ear", "Nord", "over-ear", "199.00", "standard", 24, true, "demo-001.jpg"),
                spec("DEMO-002", "Helio Quiet", "Helio", "over-ear", "249.00", "standard", 4, true, "demo-002.jpg"),
                spec("DEMO-003", "Atlas Studio", "Atlas", "over-ear", "329.00", "standard", 18, true, "demo-003.jpg"),
                spec("DEMO-004", "Kite Buds", "Kite", "in-ear", "79.00", "standard", 30, true, "demo-004.jpg"),
                spec("DEMO-005", "Nord In-Ear Pro", "Nord", "in-ear", "129.00", "standard", 16, true, "demo-005.jpg"),
                spec("DEMO-006", "Helio Sleep", "Helio", "in-ear", "89.00", "standard", 2, true, "demo-006.jpg"),
                spec("DEMO-007", "Atlas Boom", "Atlas", "bluetooth", "159.00", "standard", 22, true, "demo-007.jpg"),
                spec("DEMO-008", "Lumen Mini", "Lumen", "bluetooth", "59.90", "standard", 40, true, "demo-008.jpg"),
                spec("DEMO-009", "Nord Party", "Nord", "bluetooth", "219.00", "standard", 14, true, "demo-009.jpg"),
                spec("DEMO-010", "Helio Pocket", "Helio", "compact", "449.00", "standard", 20, true, "demo-010.jpg"),
                spec("DEMO-011", "Atlas Snap", "Atlas", "compact", "299.00", "standard", 12, true, "demo-011.jpg"),
                spec("DEMO-012", "Kite Point", "Kite", "compact", "189.00", "standard", 9, true, "demo-012.jpg"),
                spec("DEMO-013", "Nord Frame", "Nord", "mirrorless", "1299.00", "standard", 8, true, "demo-013.jpg"),
                spec("DEMO-014", "Helio A7", "Helio", "mirrorless", "899.00", "standard", 6, true, "demo-014.jpg"),
                spec("DEMO-015", "Atlas Body", "Atlas", "mirrorless", "749.00", "standard", 3, true, "demo-015.jpg"),
                spec("DEMO-016", "Nord 35mm", "Nord", "lenses", "499.00", "standard", 11, true, "demo-016.jpg"),
                spec("DEMO-017", "Helio 50mm", "Helio", "lenses", "399.00", "standard", 7, true, "demo-017.jpg"),
                spec("DEMO-018", "Atlas Zoom", "Atlas", "lenses", "629.00", "standard", 5, true, "demo-018.jpg"),
                spec("DEMO-019", "Lumen Arc", "Lumen", "desk", "69.00", "reduced", 28, true, "demo-019.jpg"),
                spec("DEMO-020", "Nord Desk", "Nord", "desk", "89.00", "reduced", 15, true, "demo-020.jpg"),
                spec("DEMO-021", "Kite Clamp", "Kite", "desk", "39.90", "reduced", 2, true, "demo-021.jpg"),
                spec("DEMO-022", "Lumen Kettle", "Lumen", "small-appliances", "49.90", "reduced", 26, true, "demo-022.jpg"),
                spec("DEMO-023", "Atlas Blender", "Atlas", "small-appliances", "79.00", "reduced", 13, true, "demo-023.jpg"),
                spec("DEMO-024", "Nord Toaster", "Nord", "small-appliances", "45.00", "reduced", 19, true, "demo-024.jpg"),
                spec("DEMO-025", "Helio Draft", "Helio", "over-ear", "199.00", "standard", 8, false, "demo-025.jpg"),
                spec("DEMO-026", "Atlas Hidden", "Atlas", "bluetooth", "99.00", "standard", 0, false, "demo-026.jpg"),
                spec("DEMO-027", "Kite Waitlist", "Kite", "compact", "159.00", "standard", 0, true, "demo-027.jpg"));
        Map<String, Product> map = new HashMap<>();
        int index = 0;
        for (ProductSpec spec : specs) {
            Product product = persistProduct(spec, vat, leaves);
            map.put(spec.sku(), product);
            Supplier primary = index % 3 == 0 ? nord : index % 3 == 1 ? helio : atlas;
            link(product, primary);
            if (index % 4 == 0) {
                link(product, atlas);
            }
            index++;
        }
        return map;
    }

    private Product persistProduct(ProductSpec spec, Map<String, VatRate> vat, Map<String, Category> leaves) {
        Product product = new Product();
        product.setSku(spec.sku());
        product.setName(spec.name());
        product.setBrand(spec.brand());
        String html = "<p>" + spec.name() + " is a demo catalog item for local previews.</p>";
        product.setDescriptionHtml(html);
        product.setDescriptionPlain(HtmlPlainText.toPlain(html));
        product.setPriceTtc(new BigDecimal(spec.priceTtc()));
        product.setVatRate(vat.get(spec.vatKey()));
        product.setCategory(leaves.get(spec.leafSlug()));
        product.setPublished(spec.published());
        product.setPublishedAt(spec.published() ? Instant.now() : null);
        product.setStockQuantity(spec.stock());
        Product saved = products.save(product);
        Media media = images.publicJpeg(spec.imageFile());
        ProductImage image = new ProductImage();
        image.setProduct(saved);
        image.setMedia(media);
        image.setSortOrder((short) 0);
        productImages.save(image);
        return saved;
    }

    private void link(Product product, Supplier supplier) {
        ProductSupplier row = new ProductSupplier();
        row.setId(new ProductSupplierId(product.getId(), supplier.getId()));
        productSuppliers.save(row);
    }

    private void seedHomepage(Map<String, Category> leaves, Map<String, Product> productMap) {
        HomepageSettings settings = homepageSettings.findById(true).orElseThrow();
        settings.setSelectionsDescription("Staff picks for the week");
        settings.setHeroKicker("MADE FOR REAL LIFE");
        settings.setHeroTitle("Useful things, chosen with care.");
        settings.setHeroCtaLabel("Shop catalog");
        settings.setHeroCtaHref("/catalog");
        homepageSettings.save(settings);
        carousel(
                0,
                "/catalog?category=" + leaves.get("over-ear").getSlug(),
                "carousel-audio.jpg",
                "LISTEN IN",
                "Headphones for long days.",
                "Shop audio");
        carousel(
                1,
                "/catalog?category=" + leaves.get("mirrorless").getSlug(),
                "carousel-photo.jpg",
                "SEE MORE",
                "Cameras that keep up.",
                "Shop photo");
        carousel(
                2,
                "/catalog?category=" + leaves.get("desk").getSlug(),
                "carousel-home.jpg",
                "SETTLE IN",
                "A calmer desk.",
                "Shop home");
        String[] picks = {"DEMO-001", "DEMO-007", "DEMO-013", "DEMO-016", "DEMO-019", "DEMO-022"};
        short order = 0;
        for (String sku : picks) {
            HomepageSelectionItem item = new HomepageSelectionItem();
            item.setSortOrder(order++);
            item.setProduct(productMap.get(sku));
            homepageSelections.save(item);
        }
    }

    private void carousel(int sortOrder, String href, String imageFile, String kicker, String title, String ctaLabel) {
        HomepageCarouselItem item = new HomepageCarouselItem();
        item.setSortOrder((short) sortOrder);
        item.setMedia(images.publicJpeg(imageFile));
        item.setHref(href);
        item.setKicker(kicker);
        item.setTitle(title);
        item.setCtaLabel(ctaLabel);
        homepageCarousel.save(item);
    }

    private static ProductSpec spec(
            String sku,
            String name,
            String brand,
            String leafSlug,
            String priceTtc,
            String vatKey,
            int stock,
            boolean published,
            String imageFile) {
        return new ProductSpec(sku, name, brand, leafSlug, priceTtc, vatKey, stock, published, imageFile);
    }

    record CatalogData(Map<String, Product> products, List<Supplier> suppliers) {
    }

    private record ProductSpec(
            String sku,
            String name,
            String brand,
            String leafSlug,
            String priceTtc,
            String vatKey,
            int stock,
            boolean published,
            String imageFile) {
    }
}
