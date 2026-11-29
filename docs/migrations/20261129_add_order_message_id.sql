ALTER TABLE seckill_order
    ADD COLUMN message_id VARCHAR(64) NULL AFTER user_id;

CREATE UNIQUE INDEX uk_order_message ON seckill_order (message_id);
