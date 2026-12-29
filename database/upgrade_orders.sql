-- Existing MySQL 8 databases only. Back up first and pause writes.
-- Resolve any returned duplicate open orders manually before running ALTER.
SELECT product_id, COUNT(*) AS open_orders FROM `transaction`
WHERE status IN ('PENDING','PAID') GROUP BY product_id HAVING COUNT(*) > 1;
SELECT transaction_id, COUNT(*) AS ratings FROM rating
GROUP BY transaction_id HAVING COUNT(*) > 1;
-- Run both ALTER statements only after resolving both checks above.
ALTER TABLE `transaction`
    ADD product_price DECIMAL(10,2) NULL,
    ADD product_title VARCHAR(200) NULL,
    ADD product_images VARCHAR(2000) NULL,
    ADD product_condition VARCHAR(50) NULL,
    ADD product_category_id BIGINT NULL,
    ADD active_product_id BIGINT GENERATED ALWAYS AS (CASE WHEN status IN ('PENDING','PAID') THEN product_id ELSE NULL END) STORED,
    ADD UNIQUE KEY uq_active_product (active_product_id),
    ADD INDEX ix_tx_product_status (product_id,status);
ALTER TABLE rating ADD UNIQUE KEY uq_rating_transaction (transaction_id);
