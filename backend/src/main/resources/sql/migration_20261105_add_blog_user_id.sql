USE like_system;

-- 为已有 blog 表补充发布者字段。先允许为空，回填历史数据后再改为 NOT NULL。
ALTER TABLE blog ADD COLUMN user_id BIGINT NULL COMMENT '发布者用户 ID' AFTER id;

-- 给已有测试博客分配发布者；真实项目中应根据历史业务数据回填。
UPDATE blog SET user_id = CASE id
    WHEN 1 THEN 1
    WHEN 2 THEN 2
    WHEN 3 THEN 3
    ELSE 1
END
WHERE user_id IS NULL;

ALTER TABLE blog MODIFY COLUMN user_id BIGINT NOT NULL COMMENT '发布者用户 ID';
ALTER TABLE blog ADD KEY idx_blog_user_id (user_id);
