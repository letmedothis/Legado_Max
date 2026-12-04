# AGENTS.md

本文件适用于仓库根目录及全部子目录。

## 开始任务前

1. 完整阅读 [CLAUDE.md](./CLAUDE.md)，遵守其中的“核心规则”“Skill 的使用”和“AI 探索项目的方式”。
2. 阅读 [docs/project-rules/README.md](./docs/project-rules/README.md) 和 [需求变更记录规范](./docs/project-rules/requirement-change-rules.md)，再按改动领域读取其他必读规范。
3. 以源码为事实来源；文档与实现冲突时，以源码为准并同步修正文档或标注其已过时。
4. 先确认当前分支和工作区状态，保留用户已有改动。本仓库默认在 `main` 上开发和提交。用户授权推送和发布后，以快进方式将本地 `main` 推送到 `origin/main`，由 GitHub Actions 检查、打包并自动发布正式版。用户要求使用分支或 PR 时按其要求操作。

## 本地开发与 GitHub Actions

在本地编写和修改代码、测试及文档，进行源码审查、链接检查与 `git diff --check`。开发完成后，调试验证、单测、lint、编译、打包和发版统一通过 GitHub Actions。AI 在本地只进行源码级检查，禁止启动 Gradle、前端开发服务器、模拟器、真机或 adb 执行运行式验证。

检查 Actions 的目标分支、提交 SHA 和触发条件。用该提交对应的运行日志定位错误，在本地修复后继续通过 Actions 验证。按各项报告实际远端结果，缺少对应运行或覆盖项时记录为待验证。开发约定见 [CLAUDE.md](./CLAUDE.md#本地开发与-github-actions)，构建与发布触发条件以 [.github/workflows/](./.github/workflows/) 为准。推送与发版仍须遵守授权边界。

## 实施与验证

- 功能改动遵循设计先行、测试先行。根据风险确定所需的构建、测试和 lint，并以目标提交的 Actions 结果确认。
- 复用项目既有 JDK 17、Gradle wrapper、`appMax` 主 flavor、minSdk 23、compileSdk/targetSdk 37，以及现有 git hooks 和 CI 规则。
- 修改协程、Room/Repository、高版本 API、Compose、事件总线等代码前，必须读取 `docs/project-rules/` 下对应规范。
- 代码修改完成后，按 `CLAUDE.md` 要求从 Standards 和 Spec 两个维度审查 diff，并报告未执行或失败的验证。
- 不通过删除测试、降低检查级别、吞掉异常或添加无依据的抑制来绕过失败。

## Git 安全红线

AI 不得自动执行以下操作：

- 未经用户授权的 `git push`、强制推送和删除远端主分支
- `git rebase`
- `git reset --hard`
- `git clean -fd`（以及其他 `git clean` 变体）
- `git commit --amend`
- 会覆盖未提交修改的 `git checkout -- <file>` 或 `git restore <file>`

明确授权后可直接推送 `main`。推送前核对目标远端和分支，遇到远端分叉时停止并说明状态。其他危险操作必须先说明目标、影响与风险并取得单独授权。不得用 `stash`、重置或清理工作区来绕过同步前检查。

本仓库以自身的 `main` 独立维护，停用上游跟踪、定期拉取和分支同步。合并本仓库分支时逐文件理解冲突，并检查无文本冲突的语义回归。

## 固定工作流入口

- 只读代码检查：`.codex/review.md`
- 分批修复问题：`.codex/fix.md`
- 构建与质量验证：`.codex/verify.md`

这些文件是提示词模板。模板和手册中的本地执行命令仅用于理解 CI 步骤与验证要求，执行位置遵循上文「本地开发与 GitHub Actions」。
