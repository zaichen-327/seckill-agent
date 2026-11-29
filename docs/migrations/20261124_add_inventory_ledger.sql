CREATE TABLE IF NOT EXISTS inventory_account (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    activity_id BIGINT NOT NULL,
    total INT NOT NULL,
    available INT NOT NULL,
    reserved INT NOT NULL DEFAULT 0,
    sold INT NOT NULL DEFAULT 0,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_inventory_activity (activity_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS inventory_ledger (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    activity_id BIGINT NOT NULL,
    order_id BIGINT NULL,
    type VARCHAR(32) NOT NULL,
    quantity INT NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_inventory_idempotency (idempotency_key),
    KEY idx_inventory_activity (activity_id, create_time),
    KEY idx_inventory_order (order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT IGNORE INTO inventory_account (activity_id, total, available, reserved, sold)
SELECT id, initial_stock, available_stock, 0, GREATEST(initial_stock - available_stock, 0)
FROM seckill_activity;
