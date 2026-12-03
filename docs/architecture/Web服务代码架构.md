# Web服务代码架构

> 适用范围：内嵌 Web 服务（HTTP / WebSocket）的代码结构与数据流。**有效**。

## 核心文件结构

```
app/src/main/java/io/legado/app/
├── service/
│   ├── WebService.kt          # Web服务主服务（后台运行、通知管理）
│   └── WebTileService.kt      # 快捷设置开关（Android 7.0+）
├── web/
│   ├── HttpServer.kt          # HTTP服务器（NanoHTTPD）
│   ├── WebSocketServer.kt     # WebSocket服务器（NanoWSD）
│   ├── ReadMe.md              # 说明文档
│   ├── socket/
│   │   ├── BookSourceDebugWebSocket.kt   # 书源调试WebSocket
│   │   ├── RssSourceDebugWebSocket.kt    # RSS源调试WebSocket
│   │   └── BookSearchWebSocket.kt        # 书籍搜索WebSocket
│   └── utils/
│       └── AssetsWeb.kt       # 静态资源服务
└── api/
    ├── ReturnData.kt          # API返回数据封装
    └── controller/
        ├── BookController.kt       # 书籍相关API
        ├── BookSourceController.kt # 书源相关API
        ├── RssSourceController.kt  # RSS源相关API
        └── ReplaceRuleController.kt # 替换规则API
```

## 服务架构

| 组件               | 端口               | 功能                            |
| ------------------ | ------------------ | ------------------------------- |
| WebService.kt      | -                  | 后台服务管理，WakeLock/WifiLock |
| HttpServer.kt      | 配置端口(默认1122) | REST API服务                    |
| WebSocketServer.kt | HTTP端口+1         | 实时通信服务                    |

## 访问边界

- 「允许局域网访问」默认开启，以延续现有配置。开启时绑定所有 IPv4 接口，允许 App 当前公布的 IP 地址以及本机地址作为 Host。关闭时两个端口都绑定 `127.0.0.1`。
- 浏览器使用内置网页。同源 HTTP 请求使用 Web 服务页面的 Origin，WebSocket 使用同一主机上 HTTP 端口的 Origin。跨站请求及 CORS 预检返回 403。写操作及可能刷新目录的两个 GET 接口还要求同源请求信号。无浏览器头的命令行客户端可发送 Bearer、`X-Legado-Client` 请求头或使用 JSON POST。
- 鉴权开关沿用现有设置。启用时，HTTP API 与 WebSocket 握手统一校验令牌。原有自定义令牌保留，未设置自定义令牌时生成随机令牌。客户端优先使用 `Authorization: Bearer`，旧的 `token` 请求头及查询参数保留作兼容入口。
- 内置网页经 `/pair` 提交令牌，再使用 HttpOnly、SameSite=Strict 的浏览器会话 Cookie。会话与当前令牌和本次服务启动绑定。更换令牌后旧会话失效。配对凭据只用于可信网络中的本地 HTTP 服务。
- JSON 请求体上限为 8 MiB，传书 multipart 请求上限为 64 MiB。WebSocket 输入在分配帧内存前检查，单条消息上限为 32 KiB，最多 128 个分片。HTTP 和 WebSocket 分别最多接纳 16 和 8 个活跃连接，入口饱和时关闭新增连接。
- 上传文件名只允许目录内的单个文件名。Web 本地封面只从应用的封面目录读取。备份通过固定路由生成，配对令牌属于设备设置。

## HTTP API接口

### GET 请求

| 路径               | 功能          |
| ------------------ | ------------- |
| `/getBookSource`   | 获取单个书源  |
| `/getBookSources`  | 获取所有书源  |
| `/getBookshelf`    | 获取书架列表  |
| `/getChapterList`  | 获取章节目录  |
| `/refreshToc`      | 刷新目录      |
| `/getBookContent`  | 获取正文内容  |
| `/cover`           | 获取封面图片  |
| `/image`           | 获取正文图片  |
| `/getReadConfig`   | 获取阅读配置  |
| `/getRssSource`    | 获取RSS源     |
| `/getRssSources`   | 获取所有RSS源 |
| `/getReplaceRules` | 获取替换规则  |

### POST 请求

| 路径                 | 功能         |
| -------------------- | ------------ |
| `/saveBookSource`    | 保存书源     |
| `/saveBookSources`   | 批量保存书源 |
| `/deleteBookSources` | 删除书源     |
| `/saveBook`          | 保存书籍     |
| `/deleteBook`        | 删除书籍     |
| `/saveBookProgress`  | 保存阅读进度 |
| `/addLocalBook`      | 添加本地书籍 |
| `/saveReadConfig`    | 保存阅读配置 |
| `/saveRssSource`     | 保存RSS源    |
| `/saveReplaceRule`   | 保存替换规则 |
| `/testReplaceRule`   | 测试替换规则 |

## WebSocket接口

| 路径               | 功能      |
| ------------------ | --------- |
| `/bookSourceDebug` | 书源调试  |
| `/rssSourceDebug`  | RSS源调试 |
| `/searchBook`      | 书籍搜索  |

## 关键扩展点

### 新增HTTP API

1. 在 `HttpServer.kt` 中添加处理路由。新增 GET API 也要登记在鉴权路由表。
2. 在 `controller/` 下创建或复用对应的 Controller。

### 新增WebSocket服务

1. 继承 `NanoWSD.WebSocket`
2. 在 `WebSocketServer.kt` 注册新路径

### 修改服务配置

- 端口：`PreferKey.webPort`（默认1122）
- WakeLock：`PreferKey.webServiceWakeLock`

### 前端页面

- 静态资源位于 `assets/web/` 目录
- Vue前端源码位于 `modules/web/`

## 核心类说明

### WebService.kt

- 继承 `BaseService`，作为Android后台服务运行
- 管理HTTP和WebSocket服务器的生命周期
- 处理网络状态变化，动态更新通知栏IP地址
- 支持WakeLock和WifiLock保持服务运行

### HttpServer.kt

- 继承 `NanoHTTPD`，轻量级HTTP服务器
- 处理GET/POST请求，路由到对应Controller
- 内置同源请求通过 Host、Origin 和鉴权检查
- 大数据响应使用Pipe流式传输

### WebSocketServer.kt

- 继承 `NanoWSD`，WebSocket服务器
- 根据URI路径创建不同的WebSocket处理器
- 用于实时调试和搜索功能

### ReturnData.kt

- API统一返回格式
- 字段：`isSuccess`、`errorMsg`、`data`
