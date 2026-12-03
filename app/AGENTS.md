# Android 应用开发指南

适用于 `app/`。入口配置以 [AndroidManifest.xml](src/main/AndroidManifest.xml) 和 [app/build.gradle](build.gradle) 为准。改协程、数据层、Compose、系统 API 或事件总线时，先按 [项目规范索引](../docs/project-rules/README.md) 读取对应规则。

## 按需求找入口

下表中的 Kotlin 路径相对于 [应用源码根目录](src/main/java/io/legado/app/)。从用户实际触发的 Activity、Fragment 或 Service 开始追踪，接着查 ViewModel、领域逻辑和持久化。

| 改动 | 源码入口 | 重点核对 |
| --- | --- | --- |
| 启动、主界面、书架 | `App.kt`、`ui/main/MainActivity.kt`、`ui/main/bookshelf/` | 查清当前书架样式使用的 Fragment，回归分组切换、滚动和返回书架后的状态。 |
| 搜书、换源、网络正文 | `ui/book/search/SearchActivity.kt` → 同目录 `SearchViewModel.kt` → `model/webBook/SearchModel.kt`。详情、目录与正文从 `model/webBook/WebBook.kt` 追踪 | 分开验证搜索、详情、目录与正文。区分 `model/analyzeRule/` 的声明式规则和 `model/jsSource/` 的单文件 JS 书源。引擎改动见 [Rhino 指南](../modules/rhino/AGENTS.md)。 |
| 阅读、排版、缓存 | `ui/book/read/ReadBookActivity.kt`、同目录 `ReadBookViewModel.kt`、`model/ReadBook.kt`。排版在 `ui/book/read/page/provider/`，缓存看 `model/CacheBook.kt` | 区分章节文本、排版页和持久化进度。按改动回归翻章、重排后的位置和从书架重开。 |
| 本地书、导出 | `model/localBook/LocalBook.kt` 分派格式。EPUB 从同目录 `EpubFile.kt` 追踪。导出入口为 `service/ExportBookService.kt` | 查看应用层的 `Book`、`BookChapter` 映射。容器解析或写入规则见 [书籍库指南](../modules/book/AGENTS.md)。导出以重新打开产物验收。 |
| 阅读外观、应用主题 | 阅读外观看 `ui/book/read/config/` 与 `help/config/ReadBookConfig.kt`、`ReadThemePresets.kt`。应用主题看 `ui/config/theme/` 与 `help/config/ApplicationThemeManager.kt` | 确认使用哪一套配置。改阅读预设时检查共用排版、昼夜切换和重启后的持久化。 |
| Room、阅读统计、备份 | `data/AppDatabase.kt`、`data/DatabaseMigrations.kt`、`data/dao/` 与 `data/repository/`。阅读统计看 `data/repository/ReadRecordRepository.kt`。备份恢复看 `help/storage/Backup.kt` 和 `Restore.kt` | Room 改动对照 [导出 schema](schemas/) 和现有迁移。恢复分别检查数据库事务、配置和文件写入，以及合并、覆盖、缺失条目和失败提示。 |
| RSS、定时任务 | RSS 入口为 `ui/main/rss/`，管理与调试在 `ui/rss/`。定时任务入口为 `ui/autoTask/`，执行看 `service/AutoTaskService.kt` | 改规则、登录或调度时，分别追踪手动入口和后台入口，确认两条路径使用的脚本与凭据范围。 |
| 网页端与 App 联动 | `service/WebService.kt` → `web/HttpServer.kt` 或 `web/WebSocketServer.kt`。HTTP 业务看 `api/controller/` | 改请求、响应协议或静态页面资源时，联读 [Web 前端指南](../modules/web/AGENTS.md) 和 [Web 三层验收规范](../docs/project-rules/e2e-testing-rules.md)。 |

## 实施与验证

1. 确认生效源码属于 `main`、特定 flavor 还是构建类型。界面有 View/XML 和 Compose 两套，沿实际入口确认实现。新增界面资源时检查默认及受影响的本地化资源。
2. 实现前确定验收输入和预期状态。从 [现有单测](src/test/) 找邻近用例。影响已落盘数据时，用升级或恢复路径验证存量数据。
3. 通过 GitHub Actions 核对主 flavor 构建、单测和 lint。涉及 R8、脚本反射或发布包行为时，确认 CI 构建了 Release APK，并查是否有覆盖对应行为的远端运行证据，缺项标为待验证。触发条件见 [CI/CD 配置参考](../docs/project-rules/ci-cd.md)。
4. 用户可见行为变化时，查 [帮助文档同步映射](../docs/help-doc-sync/map.json) 和 [更新日志规范](../docs/project-rules/update-log-rules.md)。报告实测结果及真机验证缺口。
