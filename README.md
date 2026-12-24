# 高并发点赞系统

项目按前后端分离组织：

- `backend`：Spring Boot 3 + MyBatis-Plus 后端服务
- `frontend`：Vue 3 + Vite 博客与点赞页面，见 [前端启动方式](frontend/README.md)

## 点赞状态多级缓存

详情页的单条查询和列表页的批量查询共用进程内 Caffeine 缓存，以 `(userId, blogId)` 为键；已点赞和未点赞状态都可以缓存。未登录时直接返回未点赞；本地未命中时从 Redis 读取，批量查询只读取未命中的键。Redis 查询失败时不会当作未点赞处理。

每个实例使用 HeavyKeeper 近似统计访问频率，只有进入 Top K 的键才有资格在读取 Redis 后回填本地缓存。单条和批量查询共用统计，本地命中也计数，同一批次内的重复键只计一次。默认 Top K 为 1000、4 行、每行 2048 桶、衰减底数为 1.08；缓存默认最多 10000 条，写入后 30 秒过期。Top K 未满时首次访问也可能准入；掉榜不会立即删除已经缓存的值。HeavyKeeper 不是严格的近期滑动窗口，历史热点可能继续留在候选中。

缓存用短临界区协调加载登记、回填与失效，Redis 网络访问在锁外执行。同键请求共享正在进行的加载；点赞或取消点赞仍通过 Lua 判断，调用结束后（包括异常和重复请求）保守移除本地缓存和旧加载标记，阻止旧加载结果回填。与写入重叠的旧查询仍可能返回旧结果，这不是跨实例强一致方案。

跨实例 Pub/Sub 失效通知、订阅断线与重连处理，以及缓存开关对照压测仍待完成。

## 博客标题搜索和热搜

已有 MySQL 数据库执行 [热搜建表迁移](backend/src/main/resources/sql/migration_add_blog_search_daily.sql)，新库执行 `schema.sql` 即可。

主动提交且能匹配博客标题的搜索会按天累计关键词的查询次数。热搜返回最近 7 个自然日的全站前 5 名，过滤当前已无匹配博客的词，按次数降序，同次时优先最近搜索的词。翻页、刷新榜单和清除搜索不增加次数。

### 验证方式

默认测试不连接外部服务：

```bash
mvn -f backend/pom.xml test
```

真实 Redis 测试需要一个单独的临时实例。在一个终端启动（端口应未被占用）：

```bash
redis-server --bind 127.0.0.1 --port 16389 --save '' --appendonly no --protected-mode yes
```

另一个终端在项目根目录运行服务层真实 Redis 测试：

```bash
REDIS_TEST_PORT=16389 mvn -f backend/pom.xml -Dtest=ThumbServiceRedisIntegrationTest test
```

完整 HTTP 验证还需准备 `application.yml` 对应的 MySQL 表结构。下列命令运行全部测试，
包括启动随机 HTTP 端口、真实登录、新建博客、点赞和取消的验证：

```bash
REDIS_TEST_PORT=16389 RUN_HTTP_INTEGRATION=true mvn -f backend/pom.xml clean test
```

HTTP 测试临时替换正常同步和补偿任务，避免触发后台落库；创建独立用户与博客，
并在结束时清理其数据。它验证本次缓存链路，不覆盖时间片落库和跨实例同步。
若进程被强制终止，可能需要按测试昵称 `cache-http-integration-test` 检查残留数据。
服务层 Redis 测试使用随机用户 ID，其临时时间片数据随临时 Redis 退出而丢弃。
验证结束后，在启动临时 Redis 的终端按 Ctrl-C 关闭该实例。

