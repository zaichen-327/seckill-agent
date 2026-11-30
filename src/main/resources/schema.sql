CREATE DATABASE IF NOT EXISTS seckill_db;
USE seckill_db;

CREATE TABLE IF NOT EXISTS seckill_activity (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(255) NOT NULL,
    product_id BIGINT NOT NULL,
    original_price DECIMAL(19,2) NOT NULL,
    seckill_price DECIMAL(19,2) NOT NULL,
    initial_stock INT NOT NULL,
    available_stock INT NOT NULL,
    lifecycle_status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    approved_by BIGINT NULL,
    published_at DATETIME NULL,
    start_time DATETIME NOT NULL,
    end_time DATETIME NOT NULL,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS seckill_order (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    activity_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    message_id VARCHAR(64) NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING_PAYMENT' COMMENT '订单状态',
    expire_at DATETIME NULL COMMENT '待支付过期时间',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    # 避免联合索引时，会因为找不到而查找全表，通过使用维护索引的微小成本来降低大批量sql的请求
    KEY 'idx_activity_id' ('activity_id'),
    UNIQUE KEY uk_order_message (message_id),
    KEY idx_order_status_expire (status, expire_at),
    UNIQUE KEY uk_user_activity (user_id, activity_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS seckill_user (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    username VARCHAR(50) NOT NULL UNIQUE COMMENT '用户名',
    password_hash VARCHAR(100) NOT NULL COMMENT 'BCrypt加密后的密码',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    role VARCHAR(20) NOT NULL DEFAULT 'USER' COMMENT '角色: USER 普通用户, OPERATOR 运营, ADMIN 管理员'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS audit_log (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    actor_id BIGINT NULL,
    actor_role VARCHAR(32) NULL,
    action VARCHAR(64) NOT NULL,
    target_type VARCHAR(64) NOT NULL,
    target_id BIGINT NULL,
    before_json TEXT NULL,
    after_json TEXT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_audit_target (target_type, target_id),
    KEY idx_audit_actor (actor_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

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

CREATE TABLE IF NOT EXISTS payment_record (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    payment_no VARCHAR(64) NOT NULL,
    order_id BIGINT NOT NULL,
    amount DECIMAL(19,2) NOT NULL,
    status VARCHAR(32) NOT NULL,
    callback_time DATETIME NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_payment_no (payment_no),
    UNIQUE KEY uk_payment_order (order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS reconciliation_task (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    task_no VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    started_at DATETIME NOT NULL,
    finished_at DATETIME NULL,
    total_activities INT NOT NULL DEFAULT 0,
    diff_count INT NOT NULL DEFAULT 0,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_recon_task_no (task_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS reconciliation_diff (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    task_id BIGINT NOT NULL,
    activity_id BIGINT NULL,
    diff_type VARCHAR(64) NOT NULL,
    expected_value VARCHAR(255) NULL,
    actual_value VARCHAR(255) NULL,
    detail VARCHAR(500) NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'OPEN',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_recon_diff_task (task_id),
    KEY idx_recon_diff_activity (activity_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT IGNORE INTO seckill_activity (id, name, product_id, original_price, seckill_price, initial_stock, available_stock, lifecycle_status, published_at, start_time, end_time)
VALUES (1, 'iPhone 15 Pro', 1001, 9999.00, 4999.00, 100, 100, 'PUBLISHED', NOW(), DATE_ADD(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 25 HOUR));

-- Activity 2: Started activity (starts from current time)
INSERT IGNORE INTO seckill_activity (id, name, product_id, original_price, seckill_price, initial_stock, available_stock, lifecycle_status, published_at, start_time, end_time)
VALUES (2, '小米 14', 1002, 3999.00, 1999.00, 50, 50, 'PUBLISHED', NOW(), NOW(), DATE_ADD(NOW(), INTERVAL 1 DAY));

-- Activity 3: Sold out activity
INSERT IGNORE INTO seckill_activity (id, name, product_id, original_price, seckill_price, initial_stock, available_stock, lifecycle_status, published_at, start_time, end_time)
VALUES (3, 'MacBook Pro (已售罄)', 1003, 12999.00, 6999.00, 30, 0, 'PUBLISHED', NOW(), NOW(), DATE_ADD(NOW(), INTERVAL 1 DAY));

INSERT IGNORE INTO inventory_account (activity_id, total, available, reserved, sold)
SELECT id, initial_stock, available_stock, 0, GREATEST(initial_stock - available_stock, 0)
FROM seckill_activity;
