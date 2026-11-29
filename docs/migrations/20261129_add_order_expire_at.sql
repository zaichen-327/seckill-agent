ALTER TABLE seckill_order
    ADD COLUMN expire_at DATETIME NULL COMMENT '待支付过期时间' AFTER status;

UPDATE seckill_order
SET expire_at = DATE_ADD(create_time, INTERVAL 15 MINUTE)
WHERE expire_at IS NULL;

CREATE INDEX idx_order_status_expire ON seckill_order (status, expire_at);
