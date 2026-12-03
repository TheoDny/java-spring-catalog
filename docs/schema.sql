-- Reference DDL for the catalog API.
-- PostgreSQL 16+. Application generates UUID v7 values.
-- Money columns are euros with two decimal places (numeric(12, 2)):
-- 3.49 means €3.49, 349 means €349. They are not integer cents.
-- See docs/backend/postgresql-schema.md.

CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE SEQUENCE sale_order_ref_seq;
CREATE SEQUENCE delivery_ref_seq;
CREATE SEQUENCE restock_ref_seq;

CREATE TABLE media (
    id uuid PRIMARY KEY,
    bucket text NOT NULL CHECK (char_length(bucket) BETWEEN 1 AND 63),
    object_key text NOT NULL CHECK (char_length(object_key) BETWEEN 1 AND 200),
    visibility text NOT NULL CHECK (visibility IN ('PUBLIC', 'PRIVATE')),
    content_type text NOT NULL CHECK (content_type IN ('image/jpeg', 'image/png', 'image/webp')),
    byte_size integer NOT NULL CHECK (byte_size > 0),
    width integer NOT NULL CHECK (width > 0),
    height integer NOT NULL CHECK (height > 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (bucket, object_key)
);

CREATE TABLE accounts (
    id uuid PRIMARY KEY,
    email text NOT NULL,
    password_hash text NOT NULL,
    first_name text NOT NULL CHECK (char_length(first_name) BETWEEN 1 AND 80),
    last_name text NOT NULL CHECK (char_length(last_name) BETWEEN 1 AND 80),
    role text NOT NULL CHECK (role IN ('CUSTOMER', 'EMPLOYEE', 'MANAGER', 'ADMIN')),
    photo_media_id uuid REFERENCES media (id) ON DELETE RESTRICT,
    version integer NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT accounts_email_len CHECK (char_length(email) BETWEEN 1 AND 254)
);

CREATE UNIQUE INDEX accounts_email_unique ON accounts (lower(email));

CREATE TABLE sessions (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
    secret_hash bytea NOT NULL UNIQUE,
    device_type text NOT NULL,
    browser_name text NOT NULL,
    browser_version text NOT NULL,
    operating_system text NOT NULL,
    user_agent_label text NOT NULL,
    ip_address inet NOT NULL,
    accept_language text,
    time_zone text,
    started_at timestamptz NOT NULL DEFAULT now(),
    last_seen_at timestamptz NOT NULL DEFAULT now(),
    absolute_expires_at timestamptz NOT NULL,
    revoked_at timestamptz
);

CREATE INDEX sessions_active_account ON sessions (account_id) WHERE revoked_at IS NULL;

CREATE TABLE invitations (
    id uuid PRIMARY KEY,
    email text NOT NULL,
    role text NOT NULL CHECK (role IN ('EMPLOYEE', 'MANAGER')),
    token_hash bytea NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL,
    status text NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED', 'SUPERSEDED')),
    invited_by uuid NOT NULL REFERENCES accounts (id) ON DELETE RESTRICT,
    created_at timestamptz NOT NULL DEFAULT now(),
    accepted_at timestamptz
);

CREATE UNIQUE INDEX invitations_one_pending_email
    ON invitations (lower(email))
    WHERE status = 'PENDING';

CREATE TABLE password_reset_tokens (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
    token_hash bytea NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL,
    used_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX password_reset_one_active
    ON password_reset_tokens (account_id)
    WHERE used_at IS NULL;

CREATE TABLE categories (
    id uuid PRIMARY KEY,
    parent_id uuid REFERENCES categories (id) ON DELETE RESTRICT,
    level smallint NOT NULL CHECK (level BETWEEN 1 AND 3),
    name text NOT NULL CHECK (char_length(name) BETWEEN 1 AND 80),
    slug text NOT NULL CHECK (slug ~ '^[a-z0-9-]{1,80}$'),
    description text NOT NULL DEFAULT '' CHECK (char_length(description) <= 32),
    version integer NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX categories_slug_unique ON categories (slug);
CREATE UNIQUE INDEX categories_sibling_name_unique
    ON categories (parent_id, lower(name)) NULLS NOT DISTINCT;

CREATE OR REPLACE FUNCTION categories_enforce_level()
RETURNS trigger
LANGUAGE plpgsql
AS $$
DECLARE
    parent_level smallint;
BEGIN
    IF NEW.parent_id IS NULL THEN
        NEW.level := 1;
    ELSE
        SELECT level INTO parent_level FROM categories WHERE id = NEW.parent_id;
        IF parent_level IS NULL THEN
            RAISE EXCEPTION 'category parent not found';
        END IF;
        IF parent_level >= 3 THEN
            RAISE EXCEPTION 'category cannot be nested under level 3';
        END IF;
        NEW.level := parent_level + 1;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER categories_enforce_level_trg
    BEFORE INSERT OR UPDATE OF parent_id ON categories
    FOR EACH ROW EXECUTE FUNCTION categories_enforce_level();

CREATE TABLE vat_rates (
    id uuid PRIMARY KEY,
    name text NOT NULL CHECK (char_length(name) BETWEEN 1 AND 40),
    percentage numeric(5, 2) NOT NULL CHECK (percentage >= 0 AND percentage <= 100),
    active boolean NOT NULL DEFAULT true,
    version integer NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX vat_rates_name_unique ON vat_rates (lower(name));

CREATE TABLE products (
    id uuid PRIMARY KEY,
    sku text NOT NULL CHECK (sku ~ '^[A-Za-z0-9._-]{1,64}$'),
    sku_normalized text GENERATED ALWAYS AS (lower(sku)) STORED,
    name text NOT NULL CHECK (char_length(name) BETWEEN 1 AND 160),
    brand text NOT NULL CHECK (char_length(brand) BETWEEN 1 AND 80),
    description_html text NOT NULL,
    description_plain text NOT NULL CHECK (char_length(description_plain) BETWEEN 1 AND 1000),
    search_vector tsvector GENERATED ALWAYS AS (
        setweight(to_tsvector('simple', coalesce(name, '')), 'A')
        || setweight(to_tsvector('simple', coalesce(brand, '')), 'A')
        || setweight(to_tsvector('simple', coalesce(description_plain, '')), 'B')
    ) STORED,
    price_ttc numeric(12, 2) NOT NULL CHECK (price_ttc > 0),
    vat_rate_id uuid NOT NULL REFERENCES vat_rates (id) ON DELETE RESTRICT,
    category_id uuid NOT NULL REFERENCES categories (id) ON DELETE RESTRICT,
    published boolean NOT NULL DEFAULT false,
    published_at timestamptz,
    stock_quantity integer NOT NULL DEFAULT 0 CHECK (stock_quantity >= 0),
    version integer NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX products_sku_unique ON products (sku_normalized);
CREATE INDEX products_published_category ON products (published, category_id);
CREATE INDEX products_published_price ON products (published, price_ttc);
CREATE INDEX products_brand ON products (lower(brand));
CREATE INDEX products_search_vector ON products USING gin (search_vector);
CREATE INDEX products_name_trgm ON products USING gin (name gin_trgm_ops);
CREATE INDEX products_brand_trgm ON products USING gin (brand gin_trgm_ops);
CREATE INDEX products_sku_trgm ON products USING gin (sku_normalized gin_trgm_ops);

CREATE OR REPLACE FUNCTION products_require_leaf_category()
RETURNS trigger
LANGUAGE plpgsql
AS $$
DECLARE
    cat_level smallint;
BEGIN
    SELECT level INTO cat_level FROM categories WHERE id = NEW.category_id;
    IF cat_level IS DISTINCT FROM 3 THEN
        RAISE EXCEPTION 'product category must be level 3';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER products_require_leaf_category_trg
    BEFORE INSERT OR UPDATE OF category_id ON products
    FOR EACH ROW EXECUTE FUNCTION products_require_leaf_category();

CREATE TABLE product_images (
    id uuid PRIMARY KEY,
    product_id uuid NOT NULL REFERENCES products (id) ON DELETE RESTRICT,
    media_id uuid NOT NULL REFERENCES media (id) ON DELETE RESTRICT,
    sort_order smallint NOT NULL CHECK (sort_order BETWEEN 0 AND 2),
    UNIQUE (product_id, sort_order) DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE suppliers (
    id uuid PRIMARY KEY,
    name text NOT NULL CHECK (char_length(name) BETWEEN 1 AND 120),
    description text NOT NULL CHECK (char_length(description) BETWEEN 1 AND 2000),
    version integer NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX suppliers_name_unique ON suppliers (lower(name));

CREATE TABLE product_suppliers (
    product_id uuid NOT NULL REFERENCES products (id) ON DELETE RESTRICT,
    supplier_id uuid NOT NULL REFERENCES suppliers (id) ON DELETE RESTRICT,
    PRIMARY KEY (product_id, supplier_id)
);

CREATE INDEX product_suppliers_by_supplier ON product_suppliers (supplier_id, product_id);

CREATE TABLE carts (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL UNIQUE REFERENCES accounts (id) ON DELETE CASCADE,
    version integer NOT NULL DEFAULT 0 CHECK (version >= 0),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE OR REPLACE FUNCTION carts_require_customer()
RETURNS trigger
LANGUAGE plpgsql
AS $$
DECLARE
    account_role text;
BEGIN
    SELECT role INTO account_role FROM accounts WHERE id = NEW.account_id;
    IF account_role IS DISTINCT FROM 'CUSTOMER' THEN
        RAISE EXCEPTION 'only customers have carts';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER carts_require_customer_trg
    BEFORE INSERT OR UPDATE OF account_id ON carts
    FOR EACH ROW EXECUTE FUNCTION carts_require_customer();

CREATE TABLE cart_lines (
    cart_id uuid NOT NULL REFERENCES carts (id) ON DELETE CASCADE,
    product_id uuid NOT NULL REFERENCES products (id) ON DELETE RESTRICT,
    quantity integer NOT NULL CHECK (quantity > 0),
    PRIMARY KEY (cart_id, product_id)
);

CREATE TABLE addresses (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
    full_name text NOT NULL CHECK (char_length(full_name) BETWEEN 1 AND 120),
    line1 text NOT NULL CHECK (char_length(line1) BETWEEN 1 AND 160),
    line2 text CHECK (line2 IS NULL OR char_length(line2) <= 160),
    city text NOT NULL CHECK (char_length(city) BETWEEN 1 AND 80),
    postal_code text NOT NULL CHECK (postal_code ~ '^[0-9]{5}$'),
    country char(2) NOT NULL DEFAULT 'FR' CHECK (country = 'FR'),
    is_default boolean NOT NULL DEFAULT false,
    version integer NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX addresses_by_account ON addresses (account_id);
CREATE UNIQUE INDEX addresses_one_default ON addresses (account_id) WHERE is_default;

CREATE TABLE sale_orders (
    id uuid PRIMARY KEY,
    reference text NOT NULL UNIQUE,
    shopper_type text NOT NULL CHECK (shopper_type IN ('GUEST', 'CUSTOMER')),
    customer_id uuid REFERENCES accounts (id) ON DELETE RESTRICT,
    shopper_email text NOT NULL,
    status text NOT NULL CHECK (status IN (
        'PREORDER', 'PLACED', 'PREPARING', 'SHIPPED', 'DELIVERED', 'CANCELLED'
    )),
    unpaid_token_hash bytea UNIQUE,
    order_access_token_hash bytea UNIQUE,
    expires_at timestamptz,
    address_full_name text NOT NULL,
    address_line1 text NOT NULL,
    address_line2 text,
    address_city text NOT NULL,
    address_postal_code text NOT NULL,
    address_country char(2) NOT NULL DEFAULT 'FR' CHECK (address_country = 'FR'),
    total_ht numeric(12, 2) NOT NULL CHECK (total_ht >= 0),
    total_vat numeric(12, 2) NOT NULL CHECK (total_vat >= 0),
    total_ttc numeric(12, 2) NOT NULL CHECK (total_ttc >= 0),
    cancellation_motive text CHECK (
        cancellation_motive IS NULL OR char_length(cancellation_motive) BETWEEN 1 AND 280
    ),
    cancelled_by uuid REFERENCES accounts (id) ON DELETE RESTRICT,
    version integer NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT sale_orders_shopper_link CHECK (
        (shopper_type = 'GUEST' AND customer_id IS NULL)
        OR (shopper_type = 'CUSTOMER' AND customer_id IS NOT NULL)
    ),
    CONSTRAINT sale_orders_cancel_fields CHECK (
        (status <> 'CANCELLED' AND cancellation_motive IS NULL AND cancelled_by IS NULL)
        OR (status = 'CANCELLED' AND cancelled_by IS NULL AND cancellation_motive IS NULL)
        OR (status = 'CANCELLED' AND cancelled_by IS NOT NULL AND cancellation_motive IS NOT NULL)
    ),
    CONSTRAINT sale_orders_preorder_expiry CHECK (
        status <> 'PREORDER' OR expires_at IS NOT NULL
    )
);

CREATE UNIQUE INDEX sale_orders_one_customer_preorder
    ON sale_orders (customer_id)
    WHERE status = 'PREORDER' AND customer_id IS NOT NULL;

CREATE UNIQUE INDEX sale_orders_one_guest_preorder_email
    ON sale_orders (lower(shopper_email))
    WHERE status = 'PREORDER' AND customer_id IS NULL;

CREATE INDEX sale_orders_customer_status_created
    ON sale_orders (customer_id, status, created_at DESC);

CREATE INDEX sale_orders_status_created
    ON sale_orders (status, created_at DESC);

CREATE INDEX sale_orders_preorder_expiry
    ON sale_orders (expires_at)
    WHERE status = 'PREORDER';

CREATE INDEX sale_orders_reference_trgm
    ON sale_orders USING gin (reference gin_trgm_ops);

CREATE INDEX sale_orders_email_trgm
    ON sale_orders USING gin (shopper_email gin_trgm_ops);

CREATE TABLE sale_order_lines (
    id uuid PRIMARY KEY,
    sale_order_id uuid NOT NULL REFERENCES sale_orders (id) ON DELETE CASCADE,
    sort_order smallint NOT NULL CHECK (sort_order >= 0),
    product_id uuid NOT NULL REFERENCES products (id) ON DELETE RESTRICT,
    sku text NOT NULL,
    name text NOT NULL,
    brand text NOT NULL,
    image_media_id uuid REFERENCES media (id) ON DELETE RESTRICT,
    quantity integer NOT NULL CHECK (quantity > 0),
    unit_ttc numeric(12, 2) NOT NULL CHECK (unit_ttc > 0),
    vat_percentage numeric(5, 2) NOT NULL CHECK (vat_percentage >= 0 AND vat_percentage <= 100),
    unit_ht numeric(12, 2) NOT NULL CHECK (unit_ht >= 0),
    line_ht numeric(12, 2) NOT NULL CHECK (line_ht >= 0),
    line_vat numeric(12, 2) NOT NULL CHECK (line_vat >= 0),
    line_ttc numeric(12, 2) NOT NULL CHECK (line_ttc >= 0),
    UNIQUE (sale_order_id, sort_order)
);

CREATE TABLE sale_order_events (
    id uuid PRIMARY KEY,
    sale_order_id uuid NOT NULL REFERENCES sale_orders (id) ON DELETE CASCADE,
    status text NOT NULL,
    actor_account_id uuid REFERENCES accounts (id) ON DELETE RESTRICT,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX sale_order_events_by_order ON sale_order_events (sale_order_id, created_at);

CREATE TABLE deliveries (
    id uuid PRIMARY KEY,
    sale_order_id uuid NOT NULL UNIQUE REFERENCES sale_orders (id) ON DELETE RESTRICT,
    reference text NOT NULL UNIQUE,
    status text NOT NULL CHECK (status IN (
        'PENDING', 'PREPARING', 'IN_TRANSIT', 'DELIVERED', 'CANCELLED'
    )),
    service_label text NOT NULL DEFAULT 'Internal simulated delivery',
    fee numeric(12, 2) NOT NULL DEFAULT 0 CHECK (fee = 0),
    address_full_name text NOT NULL,
    address_line1 text NOT NULL,
    address_line2 text,
    address_city text NOT NULL,
    address_postal_code text NOT NULL,
    address_country char(2) NOT NULL DEFAULT 'FR' CHECK (address_country = 'FR'),
    preparing_by uuid REFERENCES accounts (id) ON DELETE RESTRICT,
    dispatched_by uuid REFERENCES accounts (id) ON DELETE RESTRICT,
    delivered_by uuid REFERENCES accounts (id) ON DELETE RESTRICT,
    preparing_at timestamptz,
    dispatched_at timestamptz,
    delivered_at timestamptz,
    cancelled_at timestamptz,
    cancellation_motive text,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX deliveries_status_created ON deliveries (status, created_at DESC);

CREATE TABLE delivery_events (
    id uuid PRIMARY KEY,
    delivery_id uuid NOT NULL REFERENCES deliveries (id) ON DELETE CASCADE,
    status text NOT NULL,
    actor_account_id uuid REFERENCES accounts (id) ON DELETE RESTRICT,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX delivery_events_by_delivery ON delivery_events (delivery_id, created_at);

CREATE TABLE restock_orders (
    id uuid PRIMARY KEY,
    reference text NOT NULL UNIQUE,
    supplier_id uuid NOT NULL REFERENCES suppliers (id) ON DELETE RESTRICT,
    supplier_name text NOT NULL,
    status text NOT NULL CHECK (status IN (
        'DRAFT', 'SENT', 'ACCEPTED', 'REFUSED', 'PARTIALLY_ACCEPTED'
    )),
    created_by uuid NOT NULL REFERENCES accounts (id) ON DELETE RESTRICT,
    sent_by uuid REFERENCES accounts (id) ON DELETE RESTRICT,
    decided_by uuid REFERENCES accounts (id) ON DELETE RESTRICT,
    sent_at timestamptz,
    decided_at timestamptz,
    version integer NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX restock_orders_status_created ON restock_orders (status, created_at DESC);
CREATE INDEX restock_orders_reference_trgm ON restock_orders USING gin (reference gin_trgm_ops);
CREATE INDEX restock_orders_supplier_trgm ON restock_orders USING gin (supplier_name gin_trgm_ops);

CREATE TABLE restock_lines (
    id uuid PRIMARY KEY,
    restock_order_id uuid NOT NULL REFERENCES restock_orders (id) ON DELETE CASCADE,
    product_id uuid NOT NULL REFERENCES products (id) ON DELETE RESTRICT,
    sku text NOT NULL,
    name text NOT NULL,
    ordered_quantity integer NOT NULL CHECK (ordered_quantity >= 1),
    accepted_quantity integer,
    comment text CHECK (comment IS NULL OR char_length(comment) <= 280),
    sort_order smallint NOT NULL CHECK (sort_order >= 0),
    UNIQUE (restock_order_id, product_id),
    UNIQUE (restock_order_id, sort_order),
    CONSTRAINT restock_lines_accepted_range CHECK (
        accepted_quantity IS NULL
        OR (accepted_quantity >= 0 AND accepted_quantity <= ordered_quantity)
    )
);

CREATE TABLE stock_movements (
    id uuid PRIMARY KEY,
    product_id uuid NOT NULL REFERENCES products (id) ON DELETE RESTRICT,
    product_name text NOT NULL,
    sku text NOT NULL,
    delta integer NOT NULL CHECK (delta <> 0),
    resulting_quantity integer NOT NULL CHECK (resulting_quantity >= 0),
    reason text NOT NULL CHECK (reason IN (
        'SALE_RESERVED', 'PREORDER_RELEASED', 'SALE_CANCELLED_RELEASE', 'RESTOCK_ACCEPTED'
    )),
    sale_order_reference text,
    restock_reference text,
    actor_account_id uuid REFERENCES accounts (id) ON DELETE RESTRICT,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX stock_movements_created ON stock_movements (created_at DESC);
CREATE INDEX stock_movements_product_created ON stock_movements (product_id, created_at DESC);
CREATE INDEX stock_movements_reason_created ON stock_movements (reason, created_at DESC);

CREATE TABLE homepage_settings (
    id boolean PRIMARY KEY DEFAULT true CHECK (id),
    selections_description text NOT NULL DEFAULT '' CHECK (char_length(selections_description) <= 64),
    hero_kicker text NOT NULL DEFAULT '' CHECK (char_length(hero_kicker) <= 40),
    hero_title text NOT NULL DEFAULT '' CHECK (char_length(hero_title) <= 80),
    hero_cta_label text NOT NULL DEFAULT '' CHECK (char_length(hero_cta_label) <= 32),
    hero_cta_href text NOT NULL DEFAULT '/catalog' CHECK (
        char_length(hero_cta_href) BETWEEN 1 AND 200
        AND hero_cta_href ~ '^/[^:#]*$'
        AND hero_cta_href !~ '^//'
        AND hero_cta_href !~ '^/catalog/[^/?]+$'
    ),
    version integer NOT NULL DEFAULT 0 CHECK (version >= 0),
    updated_at timestamptz NOT NULL DEFAULT now()
);

INSERT INTO homepage_settings (id) VALUES (true);

CREATE TABLE homepage_carousel_items (
    id uuid PRIMARY KEY,
    sort_order smallint NOT NULL CHECK (sort_order BETWEEN 0 AND 7) UNIQUE,
    media_id uuid NOT NULL REFERENCES media (id) ON DELETE RESTRICT,
    href text NOT NULL CHECK (
        char_length(href) BETWEEN 1 AND 200
        AND href ~ '^/[^:#]*$'
        AND href !~ '^//'
        AND href !~ '^/catalog/[^/?]+$'
    ),
    kicker text NOT NULL DEFAULT '' CHECK (char_length(kicker) <= 40),
    title text NOT NULL DEFAULT '' CHECK (char_length(title) <= 80),
    cta_label text NOT NULL DEFAULT '' CHECK (char_length(cta_label) <= 32)
);

CREATE TABLE homepage_selection_items (
    sort_order smallint PRIMARY KEY CHECK (sort_order BETWEEN 0 AND 7),
    product_id uuid NOT NULL UNIQUE REFERENCES products (id) ON DELETE RESTRICT
);

-- Mail is persisted after each send attempt so staff/dev can read invitation,
-- password-reset, and order-access content even when SMTP is skipped or fails.
-- delivery_status:
--   SENT    = SMTP accepted the message
--   SKIPPED = EMAIL_ENABLED=false; the mail function returns success
--   FAILED  = SMTP was attempted and failed; the mail function throws after insert;
--             callers may catch that error so the business action still commits
CREATE TABLE outbound_emails (
    id uuid PRIMARY KEY,
    to_email text NOT NULL,
    kind text NOT NULL CHECK (kind IN (
        'INVITATION', 'PASSWORD_RESET', 'ORDER_PREORDER', 'ORDER_PLACED', 'ORDER_PREPARING',
        'ORDER_SHIPPED', 'ORDER_DELIVERED', 'ORDER_CANCELLED'
    )),
    subject text NOT NULL,
    body text NOT NULL,
    sale_order_reference text,
    delivery_status text NOT NULL CHECK (delivery_status IN ('SENT', 'SKIPPED', 'FAILED')),
    error_detail text CHECK (
        error_detail IS NULL OR char_length(error_detail) BETWEEN 1 AND 2000
    ),
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT outbound_emails_error_detail_matches_status CHECK (
        (delivery_status = 'FAILED' AND error_detail IS NOT NULL)
        OR (delivery_status IN ('SENT', 'SKIPPED') AND error_detail IS NULL)
    )
);
