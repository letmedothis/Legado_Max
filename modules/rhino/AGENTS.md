# Rhino 与 JS 引擎开发指南

适用于 `modules/rhino/`。这是 [Gradle Android library](build.gradle)。`com.script` 是本项目封装，`org.htmlunit.corejs.javascript` 是当前引擎包名。依赖由 [版本目录](../../gradle/libs.versions.toml) 声明，[settings.gradle](../../settings.gradle) 指定本地 Maven 仓库。更新引擎前先查 [本地依赖来源](../../third_party/maven/org/htmlunit/htmlunit-core-js/) 与 [上游补丁目录](../../third_party/patches/htmlunit-core-js/)。

## 按问题找执行路径

| 问题 | 源码入口 |
| --- | --- |
| 规则 JS 的变量、返回值或错误 | App 的 [AnalyzeRule](../../app/src/main/java/io/legado/app/model/analyzeRule/AnalyzeRule.kt) 和同目录 `AnalyzeUrl.kt` 驱动声明式规则。单文件 JS 书源从 [JsSourceEngine](../../app/src/main/java/io/legado/app/model/jsSource/JsSourceEngine.kt) 追踪。先对照调用方传入的 bindings、scope 和 coroutine context。 |
| 编译或执行差异 | [RhinoScriptEngine](src/main/java/com/script/rhino/RhinoScriptEngine.kt) 是运行和编译入口，`RhinoCompiledScript.kt` 执行已编译脚本，`RhinoContext.kt` 处理编译兼容。遇到兼容性问题时尽量用同一脚本比较解释执行与编译后执行。 |
| 协程切线程、嵌套执行与作用域 | [RhinoContextElement](src/main/java/com/script/rhino/RhinoContextElement.kt) 按当前线程是否已绑定这一个 Context 决定进入、复用或报错。改调用链时对照同步和挂起分支，回归正常返回、异常、取消及嵌套调用，验证后续脚本能继续执行。 |
| JS 调用 Java、Release 才失败 | 引擎包装和类访问控制在 [模块 Rhino 实现](src/main/java/com/script/rhino/)，应用侧书源能力在 [JsSourceSandbox](../../app/src/main/java/io/legado/app/model/jsSource/JsSourceSandbox.kt)。反射与类名问题同时检查 [库 consumer rules](consumer-rules.pro) 和 [App R8 规则](../../app/proguard-rules.pro)。保持现有脚本权限边界，按调用方契约验证允许与拒绝的路径。 |

## 修改与验证

1. 从实际书源、RSS 或定时任务调用链中提取最小脚本，优先使用本地输入和可重复的断言。作用域改动要核对重复调用之间变量可见性。改协程前读 [协程规范](../../docs/project-rules/coroutine-rules.md)。
2. 通过 GitHub Actions 核对模块随 App 的构建结果和相关单测，按风险确认 lint 覆盖。类访问规则已有 [RhinoClassShutterTest](../../app/src/test/java/io/legado/app/RhinoClassShutterTest.kt)。
3. 引擎、反射或 keep 规则变更时核对 CI 的 Release APK 构建结果，以及 Release 包是否有实际执行相关脚本的远端证据。只有打包结果时，将脚本运行标为待验证。
