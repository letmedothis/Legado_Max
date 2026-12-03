# 内置 Web 前端开发指南

适用于 `modules/web/`。这是 Vue 3、TypeScript 和 Vite 前端，构建脚本和运行时要求见 [package.json](package.json)。它通过 HTTP 和 WebSocket 使用阅读 App 的后端。

## 按问题找源码

| 改动 | 入口与调用边界 |
| --- | --- |
| 路由或页面 | 从 [router/index.ts](src/router/index.ts) 找对应书架、书源或备份路由，再随组件导入定位页面。路由使用 hash history。生产构建使用相对资源路径，改页面路径时核对刷新和 APK 内的静态资源加载。 |
| 书架、编辑、备份 API | 从 [src/api/](src/api/) 追到请求封装。Axios 初始地址按 [axios.ts](src/api/axios.ts) 的顺序解析，依次为 `VITE_API`、浏览器保存的 `remoteUrl` 和当前 origin。错误响应也要按服务端契约处理。 |
| 实时搜索与调试 | 在 [api.ts](src/api/api.ts) 查 WebSocket 建连与消息，再对照 [App WebSocketServer](../../app/src/main/java/io/legado/app/web/WebSocketServer.kt) 和同级 `socket/` 实现。后端服务启动见 [WebService](../../app/src/main/java/io/legado/app/service/WebService.kt)，WebSocket 端口由它按 HTTP 端口加一创建。 |
| App 后端与静态资源 | HTTP 路由见 [HttpServer](../../app/src/main/java/io/legado/app/web/HttpServer.kt)，处理器见 [api/controller](../../app/src/main/java/io/legado/app/api/controller/)。APK 内置页面取自 `app/src/main/assets/web/vue/`。修改 Vue 页面在本目录编辑源码，并按构建路径生成产物。 |

## 开发与验证

1. 通过 [Build Web](../../.github/workflows/web.yml) 核对目标提交的工作流是否执行了类型检查与生产构建。实际命令和依赖要求见 [构建手册](../../docs/project-rules/build-commands.md#web-前端modulesweb)。
2. 核对资产来源与验证版本。可复用的 Build Web 工作流上传 `web-assets`，APK 构建任务下载同一运行的产物并替换 runner 中的内置资产目录。源码与构建产物通过提交 SHA 对应，生成文件由 Actions 保管。
3. 行为改动按 [三层验收规范](../../docs/project-rules/e2e-testing-rules.md) 检查可用的远端证据，覆盖真实接口、浏览器交互和 App 最终效果。接口至少覆盖一条失败或边界路径。现有 Actions 缺少任一覆盖时，逐项标为待验证。
