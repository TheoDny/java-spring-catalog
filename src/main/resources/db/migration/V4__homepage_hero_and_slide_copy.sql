ALTER TABLE homepage_settings
    ADD COLUMN hero_kicker text NOT NULL DEFAULT '' CHECK (char_length(hero_kicker) <= 40),
    ADD COLUMN hero_title text NOT NULL DEFAULT '' CHECK (char_length(hero_title) <= 80),
    ADD COLUMN hero_cta_label text NOT NULL DEFAULT '' CHECK (char_length(hero_cta_label) <= 32),
    ADD COLUMN hero_cta_href text NOT NULL DEFAULT '/catalog' CHECK (
        char_length(hero_cta_href) BETWEEN 1 AND 200
        AND hero_cta_href ~ '^/[^:#]*$'
        AND hero_cta_href !~ '^//'
        AND hero_cta_href !~ '^/catalog/[^/?]+$'
    );

ALTER TABLE homepage_carousel_items
    ADD COLUMN kicker text NOT NULL DEFAULT '' CHECK (char_length(kicker) <= 40),
    ADD COLUMN title text NOT NULL DEFAULT '' CHECK (char_length(title) <= 80),
    ADD COLUMN cta_label text NOT NULL DEFAULT '' CHECK (char_length(cta_label) <= 32);
