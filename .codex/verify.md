# Legado_Max 验证工作流

本地负责源码编辑和静态审查。调试、单测、lint、构建、打包和发版通过 GitHub Actions。开始前阅读根级 `AGENTS.md`、`CLAUDE.md` 和 [CI/CD 配置参考](../docs/project-rules/ci-cd.md)。

1. 在本地审查 diff 和 Git 状态，确定目标提交与影响范围。
2. 功能分支及目标为 `main` 的 PR 在 Actions 核对 AppMax JVM 单测、Android lint 和帮助文档映射。PR 的打包运行提供测试 APK。
3. `main` 的自动发布和手动发布先完成质量检查与 Web 构建，再进入 APK 打包。核对同一提交的运行、下载产物与分发状态。
4. Release/R8、脚本反射及 Web 行为变更时，说明对应运行是否覆盖所需场景。没有对应运行证据时逐项标为待验证。
5. 交付时分别报告 Standards 与 Spec 审查结果、Actions 链接与未覆盖项。Git 操作与发布授权遵守根级规则。
