CREATE DATABASE IF NOT EXISTS like_system DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE like_system;

CREATE TABLE IF NOT EXISTS `user` (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    nickname VARCHAR(64) NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS blog (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL COMMENT '发布者用户 ID',
    title VARCHAR(128) NOT NULL,
    content TEXT NOT NULL,
    like_count BIGINT NOT NULL DEFAULT 0,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
    ,KEY idx_blog_user_id (user_id)
);

CREATE TABLE IF NOT EXISTS thumb (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    blog_id BIGINT NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_user_blog (user_id, blog_id),
    KEY idx_blog_id (blog_id),
    KEY idx_user_id (user_id)
);

-- 每个临时时间片只允许成功落库一次；与点赞记录、点赞数在同一事务提交。
CREATE TABLE IF NOT EXISTS thumb_sync_batch (
    batch_key VARCHAR(64) PRIMARY KEY,
    processed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS blog_search_daily (
    search_day DATE NOT NULL,
    keyword VARCHAR(128) NOT NULL,
    search_count BIGINT NOT NULL,
    last_searched_at DATETIME(6) NOT NULL,
    PRIMARY KEY (search_day, keyword)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
