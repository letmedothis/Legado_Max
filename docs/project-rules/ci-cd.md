# CI/CD 配置参考（GitHub Actions）

> 本文档记录 `.github/workflows/` 下各 workflow 的职责与触发条件，属**工程配置参考**。
> **什么时候读**：CI 报错、要调整 workflow、想确认发版 / 构建流程时。
> 以目标提交的 GitHub Actions 结果确认 lint 与编译状态。验证位置和授权边界见 [根级开发约定](../../CLAUDE.md#本地开发与-github-actions)。格式检查（spotless）为可选，不阻塞 CI，见下方清单。

## 当前 workflows

| 文件                    | 名称                     | 触发                                             | 职责                                                                                                                                                                                         |
| ----------------------- | ------------------------ | ------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `test.yml`              | Main Build and Release   | `main` push 或选择 `main` 手动运行               | 调用质量检查和 Web 构建，再打 3 个 Release flavor 与 AppMax Debug。构建通过后由 `publish` 发布到 GitHub Releases。                                                                           |
| `lint.yaml`             | Quick Lint and Compile   | 功能分支 push、目标为 `main` 的 PR、发布流程调用 | 运行 commitlint、帮助映射、可选格式检查、AppMax JVM 单测与 Android lint。该步骤失败时，把编译错误、AAPT 错误、测试失败摘要和 Lint 错误写成该作业页面上公开可见的注解（步骤日志需登录查看）。 |
| `build-onlyDebug.yaml`  | Build PR and Debug APKs  | 目标为 `main` 的 PR 或手动运行                   | 构建同一提交的 Web 产物与四种 APK 变体，作为运行产物供调试下载。                                                                                                                             |
| `reader-regression.yml` | Reader device regression | 手动选择分支运行                                 | 用 JDK 17 在 API 23、26、29、31、34 模拟器运行 AppMax Debug 的 `ReaderRegressionTest`。报告按提交 SHA 和 API 分开上传，不触发发布。                                                          |
| `web.yml`               | Build Web                | APK 工作流调用或手动运行                         | 生成并上传 `web-assets`；同一运行的 APK job 下载该产物。                                                                                                                                     |

本地 `main` 提交后，经用户授权推送和发布，以快进方式推送到 `origin/main`。这次 push 自动执行质量检查、Web 构建和 APK 打包，通过后发布正式版。产物也可在该次 Actions 运行中下载。Web 和 Android 同时变化时只执行一次 APK 构建矩阵。需要预发布时，在同一工作流中选择 `main` 并手动运行。

用户下载入口为 [本仓库 GitHub Releases](https://github.com/letmedothis/Legado_Max/releases)。Actions 工件用于跨 job 交付 APK 和保留测试报告、混淆映射等诊断材料。发版前会核对三个 Release 变体各含三个 ABI，以及一个通用 Debug APK。

质量检查、Web 构建、版本准备、APK 打包或发布任一环节失败时，`Generate failure report` 会在同一次发布运行里自动执行。运行页的 Summary 显示失败步骤及日志链接，Artifacts 中的 `failure-report` 收录摘要和本次运行可取得的单测、Android Lint 报告。失败的质量检查仍会阻止打包与发布。

设备回归只检查配置序列化、写入失败保护、媒体信息过滤、操作标签和大图采样。位图分配量不能代表进程峰值内存。读屏、锁屏、系统目录提供方和网页下载仍需单独验证。

## 版本编号

- `prepare` 按 Actions 运行创建时间生成上海时区版本名 `3.YY.MMDDHHmm.<run_number>`，例如 `3.26.12031200.38`。这套编号用于 APK 文件名、Release 标题和 Git 标签。Debug 包的 Android `versionName` 保留现有 `debug` 后缀。
- Android `versionCode` 采用 `300000000 + run_number`，高于迁移前的 `yyDDDHHmm` 版本码。同一发布的所有包共用同一版本码。保留唯一发布 workflow 与其运行序号；如需迁移 workflow，应先确定新版本码基线。
- 推送 `main` 发布正式版。手动运行时可选择发布类型，默认预发布。正式标签为版本名，预发布标签加 `beta-`，都绑定构建提交。
- 重跑复用原编号。已有同标签且提交、附件均匹配时跳过上传，未完成的同名草稿需要先核对。旧运行发现已有更新的发布标签时会停止发布。

## 发布说明（Release Notes）的组成

发布正文由两段拼成，分别对应「面向用户的变化」和「谁贡献了什么」：

| 段落       | 来源                                                             | 维护方式                               |
| ---------- | ---------------------------------------------------------------- | -------------------------------------- |
| 更新内容   | `app/src/main/assets/web/help/md/updateLog.md` 首个日期分组      | 人工维护，规范见 `update-log-rules.md` |
| 贡献者章节 | `.github/scripts/release-notes.mjs`（Node 20，仅用全局 `fetch`） | CI 每次发布自动生成，无需人工维护      |

贡献者章节的生成规则：

- **区间**：以上一次已发布 Release（跳过草稿与「本次正在发布的 tag」）为基线，`compare(base...head)` 取本次发布包含的提交；没有 Release 时退化为最近 100 个提交。
- **PR 归属**：对每个提交调 `GET /commits/{sha}/pulls` 反查已合并 PR（默认最多 250 次，超出部分只列提交不列 PR）。
- **过滤**：跳过合并提交（多父提交）与自动化账号提交（`*[bot]`、`github-actions`、`actions-user`、`web-flow` 等），跳过的条数会在正文里注明。
- **分组**：PR 记在 PR 作者名下，提交记在提交作者名下；`Co-authored-by` 尾注能映射到 GitHub 账号时补出协作贡献者，其提交标注「（协作）」。
- **输出结构**：`### 🤝 本次发布的贡献者` → 汇总（PR 数 / 提交数 / 贡献者数 + 对比范围链接）→ `#### 📌 PR 一览` 表格（PR、标题、贡献者）→ `#### 👤 按贡献者查看`（每人列出其 PR 与提交记录）。
- **降级**：任一 API 失败都只写一句提示，退出码仍为 0，绝不阻塞发版；生成结果同时写进 job 日志便于排查。
- **落地渠道**：本仓库的 GitHub Releases。正式版和预发布共用该页面。

排查发布说明时，在对应提交的 Actions 日志中查看 `Generate Contributor Notes`。发布流程以 `github.repository` 和本次构建提交为输入，使用本仓库的 Release 与提交历史。

## 检查项与工具链清单

CI 里用到的检查工具分散在各 workflow 中，这里集中登记，方便对照「配置在哪、谁在用、是否必过」。

| 工具 / 检查项                  | 作用                                                                                                             | 配置位置                                                                                                                                           | 在 CI 中的使用                                                                                          | 状态                                                                                     |
| ------------------------------ | ---------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------- |
| commitlint                     | 提交消息规范（Conventional Commits，中文）                                                                       | `.commitlintrc.js`（含 `ignores` 放行历史遗留裸「更新日志」）                                                                                      | lint.yaml「Check Commit Messages」，`commitlint 从 PR 基线或推送前提交检查到 HEAD`                      | 硬性必过                                                                                 |
| husky + lint-staged + prettier | 本地 git 钩子：commit-msg 调 commitlint、pre-commit 对 js/ts/jsx/tsx/vue/md 跑 prettier + help-doc-sync 映射校验 | `.husky/`、`package.json` 的 `lint-staged` 段                                                                                                      | 仅本地生效（CI 不跑 prettier，`npm ci --ignore-scripts` 是为了跑 commitlint）                           | 硬性（本地）                                                                             |
| spotless + ktlint              | Kotlin 格式检查（尾随逗号、导入、换行等）                                                                        | 根 `build.gradle` 的 `spotless` 块（`ratchetFrom origin/main`；`editorConfigOverride` 关闭的多项冲突规则清单见 build-commands.md Kotlin 格式一节） | lint.yaml「Kotlin Format Check」，`./gradlew spotlessCheck`                                             | **可选**（`continue-on-error`，只警示不阻塞；本地可 `./gradlew spotlessApply` 自动修复） |
| Android Lint                   | 静态分析（可用性 / 性能 / API 兼容等）                                                                           | 模块 `build.gradle`（`lint` 选项）                                                                                                                 | lint.yaml「AppMax JVM Unit Tests and Android Lint」，`:app:lintAppMaxDebug`                             | 硬性必过                                                                                 |
| help-doc-sync                  | 校验 `docs/help-doc-sync/map.json` 映射的有效性                                                                  | `docs/help-doc-sync/`（机制说明见该目录 `pre-commit-hook自动运行机制.md`）                                                                         | lint.yaml「Help Doc Map Verify」，`node scripts/help-doc-sync.mjs --verify`；同时为本地 pre-commit 钩子 | 硬性必过                                                                                 |
| JVM 单元测试                   | 纯函数与 ViewModel 单测                                                                                          | `app/src/test/java/`                                                                                                                               | lint.yaml「AppMax JVM Unit Tests and Android Lint」，任务为 `:app:testAppMaxDebugUnitTest`              | 硬性必过                                                                                 |

配套说明：

- CI 中 commitlint 与 help-doc-sync 依赖 Node 环境：lint.yaml 先 `npm ci --ignore-scripts` 安装（`package-lock.json` 已入库，勿忽略）。
- Gradle 用户目录由 `gradle/actions/setup-gradle` 管理。质量检查允许各开发分支的 push 保存缓存，PR 只读。
- 合并单测工作流后，已有规则集若要求旧 `unit-test` 检查，应改为要求 `lint.yaml` 的 `check`。PR 打包产物与质量检查结果都可从目标提交对应的 Actions 查看。
- workflow 中用到 JDK 17（temurin），JDK、Gradle 版本以 `.github/workflows/` 与 `gradle/wrapper` 为准。

## 使用注意

- workflow 文件以推送分支为准，本地改动后推到对应分支才会触发。
- 涉及签名的改动需核对 `app/build.gradle` 的签名配置，以及 `test.yml` 使用的构建变体。
- 新加 workflow 后在本表登记，保持索引与实际文件一致（与 project-rules 维护约定一致）。
