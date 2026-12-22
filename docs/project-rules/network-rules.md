# 网络层规范（P0）

> 适用范围：`help/http/`、`lib/cronet/`、`model/WebBook`、所有走 `OkHttp` 的书源/Fetcher。
> 本文件是 [project-rules 覆盖矩阵](./README.md) 标注的 P0 缺口补齐。

## 1. 双栈选择策略（现状 + 红线）

- 客户端以 OkHttp 为基础：入口 `help/http/HttpHelper.kt` 的 `okHttpClient` / `getProxyClient()`。
- Cronet 通过 `AppConfig.isCronet` 开关启用：`Cronet.loader?.install()` 成功后，
  以 `CronetInterceptor` 注入；**install 失败必须静默回退 OkHttp**，不得中断请求或崩溃。
- UA 与 Cronet 主版本绑定（`BuildConfig.Cronet_Main_Version`），换版本时 UA 随之变化，
  书源若依赖 UA 白名单需同步评估。
- 禁止在调用点自行判断"用哪个栈"；选择逻辑只放在 `HttpHelper`。
- `CronetCoroutineInterceptor` 目前仍有 `TODO("Not yet implemented")`，
  新增调用前必须确认该拦截器路径是否已实现，否则走标准 interceptor。

## 2. 超时与重试

- 所有请求必须显式设置 connect / read / write 超时，禁止依赖 OkHttp 默认值。
- 重试只针对幂等请求（GET / HEAD），且必须有次数上限与退避；
  POST（登录、签到、上传进度）禁止自动重试，避免重复副作用。
- 书源可自定义超时，但必须被全局上限 clamp，防止单源把整个搜索/校源拖死。

## 3. 响应解析线程

- 网络 IO 用 `suspend` 封装（`OkHttpUtils.newCallResponse` / `newCallStrResponse`），
  调用方在 `Dispatchers.IO` 上执行；禁止在 `Main` 上读响应体。
- `Response.body.string()` 是一次性读取，重复读必须用 `peekBody()` 或先缓存字符串。
- 大响应（整页 HTML、图片、整本 EPUB）禁止整块读进内存后反复 copy；走流式解析或临时文件。

## 4. Cookie 与登录态

- Cookie 管理见 `docs/architecture/cookie-management-design.md`；
  普通书源用全局域名容器，定时任务用按任务分桶的 `TaskCookieStore`，两者互不可见。
- 禁止把 cookie 明文写入日志；`AppLog` 输出必须脱敏（见日志规范，P2 待补）。

- 书源脚本请求异常只记录操作、主机及异常类型。文件名探测仅记录主机、状态码和有效长度。调试事件复制与导出的网络字段由 `SafeDiagnostics.forExport` 过滤，排除 URL 路径、查询串、请求头、Cookie 与正文。

## 5. 代理与自签证书

- 代理客户端走 `getProxyClient(proxy)` 并用 `ConcurrentHashMap` 缓存，
  禁止每请求 new 一个 `OkHttpClient`（连接池与线程无法复用）。
- 信任自签证书 / 跳过校验只在用户显式开启时生效，且不得改变全局默认 client。
