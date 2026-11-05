USE like_system;

INSERT INTO `user` (id, nickname) VALUES
    (1, 'Alice'),
    (2, 'Bob'),
    (3, 'Charlie')
ON DUPLICATE KEY UPDATE nickname = VALUES(nickname);

INSERT INTO blog (id, user_id, title, content, like_count) VALUES
    (1, 1, 'Spring Boot 入门', '介绍 Spring Boot 项目的基础搭建和启动流程。', 2),
    (2, 2, 'MyBatis-Plus 使用实践', '介绍 BaseMapper、Service 和分页插件的基本使用。', 1),
    (3, 3, '高并发点赞系统设计', '讨论 Redis、消息队列和批量写库在点赞系统中的应用。', 0)
ON DUPLICATE KEY UPDATE
    user_id = VALUES(user_id),
    title = VALUES(title),
    content = VALUES(content),
    like_count = VALUES(like_count);

INSERT INTO thumb (user_id, blog_id) VALUES
    (1, 1),
    (2, 1),
    (1, 2)
ON DUPLICATE KEY UPDATE user_id = VALUES(user_id);
