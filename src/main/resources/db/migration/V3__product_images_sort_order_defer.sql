-- Swapping sort_order 0↔1 (or any permutation) updates rows one-by-one.
-- The IMMEDIATE unique on (product_id, sort_order) fails mid-statement;
-- bootRun then dispatched /error as 401. CHECK (0–2) forbids a temp slot.
ALTER TABLE product_images DROP CONSTRAINT product_images_product_id_sort_order_key;
ALTER TABLE product_images
    ADD CONSTRAINT product_images_product_id_sort_order_key
    UNIQUE (product_id, sort_order) DEFERRABLE INITIALLY DEFERRED;
