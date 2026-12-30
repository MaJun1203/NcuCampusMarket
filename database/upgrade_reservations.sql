-- MySQL 8. Stop old application instances and back up before migrating.
-- Requires the previous order snapshot and order timeout migrations.
ALTER TABLE `transaction`
    CHANGE COLUMN payment_deadline reservation_deadline BIGINT NULL COMMENT '预约确认截止时间，Unix 秒',
    ADD COLUMN meetup_at BIGINT NULL,
    ADD COLUMN meetup_place VARCHAR(120) NULL,
    DROP INDEX uq_active_product,
    DROP COLUMN active_product_id;

ALTER TABLE `transaction`
    ADD active_product_id BIGINT GENERATED ALWAYS AS
        (CASE WHEN status IN ('PENDING','ACCEPTED','RECEIVED','PAID') THEN product_id ELSE NULL END) STORED,
    ADD UNIQUE KEY uq_active_product (active_product_id);

-- Start a fresh 24-hour window for pending reservations. Keep legacy PAID protected.
UPDATE `transaction` SET reservation_deadline=UNIX_TIMESTAMP()+86400,update_time=update_time
WHERE status='PENDING';
UPDATE product p JOIN `transaction` t ON p.id=t.product_id
SET p.status='RESERVED' WHERE t.status IN ('PENDING','PAID');
