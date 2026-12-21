-- 已有数据库运行本迁移。新数据库通过 schema.sql 建表。
USE like_system;

CREATE TABLE IF NOT EXISTS blog_search_daily (
    search_day DATE NOT NULL,
    keyword VARCHAR(128) NOT NULL,
    search_count BIGINT NOT NULL,
    last_searched_at DATETIME(6) NOT NULL,
    PRIMARY KEY (search_day, keyword)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
