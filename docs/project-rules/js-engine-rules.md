# JS 引擎规范（P0）

> 适用范围：`modules/rhino`、`model/analyzeRule/`、`model/jsSource/`、书源/定时任务脚本执行路径。
> 背景：引擎已从 `org.mozilla:rhino` 切到 `org.htmlunit:htmlunit-core-js`（见 `modules/rhino/AGENTS.md`）。
> 本文件是 [project-rules 覆盖矩阵](./README.md) 标注的 P0 缺口补齐，供 Code Review 参照。

## 1. 包名与 keep（红线）

- 引擎类只从 `org.htmlunit.corejs.javascript.*` 引用，禁止再出现 `org.mozilla.javascript.*` 的新引用。
- 引擎依赖类名/方法名做反射（`JavaMembers`、`NativeJavaPackage`、ClassShutter 白名单），
  release 包必须保留 `modules/rhino/consumer-rules.pro` 的 `-keep` 块。
- **凡按名字被脚本调用的宿主类**（`JsExtensions` 继承链、`JsSourceSandbox`、`TaskCookieStore` 等），
  必须在 `app/proguard-rules.pro` 显式 `-keep`。历史事故：改引擎未改 consumer rules、
  JS 沙箱类不在继承链上、任务 cookie 门面被裁剪，均导致 release 包脚本全崩而 debug 正常。
- 新增宿主桥接类时，同一 PR 必须同步 keep 规则，并在 CI `test.yml` 的
  `Verify JS bridge keep rules in release mapping` 步骤中登记该类的 fully-qualified name。

## 2. 线程模型

- **脚本求值不在主线程执行**。OCR/正则替换/网络回调等重活放 `Dispatchers.IO`；
  CPU 密集（大 JSON、长正则）用 `Dispatchers.Default`。
- 每个作用域（书源共享作用域、任务隔离作用域、JS 书源沙箱）的并发访问必须串行化：
  用 `Mutex` 或对 Rhino `Context` 的作用域加锁，禁止两个协程同时 enter 同一 `Scriptable`。
- `webView(...)` / 登录 UI 等需要主线程的桥接方法，内部 `withContext(Main)` 切换，
  不得要求调用方切线程。
- 作用域生命周期跟随宿主：书源作用域按书源隔离、任务作用域一次性隔离，删除时清理
  变量、cookie、profile（见 updateLog 2026/11/15 定时任务隔离基建）。

## 3. 超时与取消

- 网络型书源规则：用 `Coroutine<T>.timeout(...)` 或 `withTimeout`，超时值走配置，禁止无限等待。
- 脚本求值循环（while(true)、大数组 map）必须在作用域入口设总超时；
  `JsSourceUpsert` 已有 `timeoutMillis` + `withTimeout` 写法可作参考。
- 协程取消必须向脚本层传播：捕获 `CancellationException` 时直接 rethrow，
  禁止 `catch (Exception)` 后吞掉（会让取消失效、任务挂死）。
- 超时/失败不得写坏共享作用域；失败路径要能重入（重跑同一脚本得到一致结果）。

## 4. JS ↔ Java 异常边界

- 脚本调用宿主方法抛出的异常，桥接层统一包成 `ScriptException` 并带可定位信息
  （书源名 / 任务名 / 函数名），`stackTrace` 写入 `AppLog`，用户侧只显示摘要。
- 宿主方法禁止把 `Throwable` 原样冒泡到脚本，避免把内部实现细节暴露给书源规则。
- 白名单：`Packages.io.legado.app.*` 默认拒绝；新增放行项必须在注释里写明理由与影响范围
  （历史：放行 `BookSource` 是为修复 `loginUi v2` 探测）。
- 空值约定：桥接方法返回 `String?` 时脚本侧按 `null` 处理，禁止返回 `"null"` 字面量。

## 5. 测试与验证

- 引擎升级 / keep 规则变更后，必须在 release 变体跑一次脚本 smoke（见 `test.yml` 的
  R8 映射校验步骤），并确认 debug 与 release 行为一致。
- 书源/JS 调试页的验证用 `docs/architecture/adb免点击验证数据驱动功能.md` 的 logcat 锚点法。
