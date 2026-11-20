-- 已有数据库执行一次；新数据库由 schema.sql 建表。
CREATE TABLE IF NOT EXISTS thumb_sync_batch (
    batch_key VARCHAR(64) PRIMARY KEY,
    processed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);
