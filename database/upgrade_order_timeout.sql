-- Existing MySQL 8 databases. Back up and stop old writers before upgrading.
ALTER TABLE `transaction`
    ADD COLUMN payment_deadline BIGINT NULL COMMENT '付款截止时间，Unix 秒',
    ADD COLUMN cancel_reason VARCHAR(20) NULL,
    ADD INDEX ix_tx_deadline (status, payment_deadline, id);

-- Give existing unpaid orders a 30-minute grace period from migration.
UPDATE `transaction`
SET payment_deadline = UNIX_TIMESTAMP() + 1800, update_time = update_time
WHERE status = 'PENDING' AND payment_deadline IS NULL;
