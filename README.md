# 高并发点赞系统

项目按前后端分离组织：

- `backend`：Spring Boot 3 + MyBatis-Plus 后端服务
- `frontend`：Vue 3 + Vite 博客与点赞页面，见 [前端启动方式](frontend/README.md)

## 单条点赞状态缓存

`ThumbServiceImpl.hasThumb()` 通过 `ThumbStatusCache.getOrLoad()` 查询本地缓存，
未命中时读取 Redis。已点赞和未点赞均允许缓存；当前暂不设置热点准入。
列表仍走原有批量 HMGET，后续单独接入本地缓存。

缓存用一个短临界区协调加载登记、回填与失效，Redis 网络访问在锁外执行。
同键请求共享正在进行的加载；写请求结束时移除缓存和旧加载标记，
失效后新请求重新读取 Redis，旧加载完成也不能覆盖新缓存。
与写入重叠的旧查询仍可能返回旧结果，这不是跨实例强一致方案。

点赞、取消均继续通过 Lua 判断；Lua 调用结束（包括异常、重复请求）后保守失效。
跨实例通知、热点检测和批量缓存属于后续工作。

## 博客标题搜索和热搜

已有 MySQL 数据库执行 [热搜建表迁移](backend/src/main/resources/sql/migration_add_blog_search_daily.sql)，新库执行 `schema.sql` 即可。

主动提交搜索会按天累计关键词的查询次数。热搜返回最近 7 个自然日的全站前 5 名，按次数降序，同次时优先最近搜索的词。翻页、刷新榜单和清除搜索不增加次数。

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

