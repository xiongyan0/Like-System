# 博客与点赞

前端使用 Vue 3 和 Vite。先启动 Spring Boot 和项目所用的 MySQL、Redis，再从仓库根目录运行以下命令。

```bash
cd frontend
npm ci
npm run dev
```

打开 Vite 输出的本地地址。开发和预览时，Vite 把 `/api` 转发到 `http://127.0.0.1:8080`。可以用环境变量 `LIKE_API_TARGET` 指定其他后端地址。

列表每页显示 10 篇博客。游客可以浏览列表和详情。用已有的演示用户 ID 登录后，可以发布博客，在列表或详情页点赞或取消点赞，并编辑或删除自己发布的博客。登录凭证保存在当前标签页的会话存储中，刷新页面后会重新验证登录。

`npm run build` 生成 `dist/`。独立部署时，把 `/api` 转发至 Spring Boot，其余应用路径（如 `/blog/123`）回退到 `index.html`，以支持直接打开和刷新详情。

