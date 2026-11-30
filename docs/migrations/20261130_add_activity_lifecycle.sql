ALTER TABLE seckill_activity
    ADD COLUMN lifecycle_status VARCHAR(32) NOT NULL DEFAULT 'DRAFT' AFTER available_stock;

ALTER TABLE seckill_activity
    ADD COLUMN approved_by BIGINT NULL AFTER lifecycle_status;

ALTER TABLE seckill_activity
    ADD COLUMN published_at DATETIME NULL AFTER approved_by;

UPDATE seckill_activity SET lifecycle_status = 'PUBLISHED' WHERE lifecycle_status = 'DRAFT';

UPDATE seckill_activity
SET published_at = NOW()
WHERE lifecycle_status = 'PUBLISHED' AND published_at IS NULL;
