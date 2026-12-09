# AI 朗读引擎设计（DeepSeek / 小米 MiMo TTS）

> 适用范围：`model/aiTts/`、`model/ReadAloud.kt` 中 AI 引擎分支、`service/HttpReadAloudService.kt` 的 AI 取流分支、朗读引擎配置界面。
> 状态：已落地（2026-12），后续若接口或播放链路变化，以代码为准并同步本文件。

## 1. 目标

在既有「系统 TTS / 在线朗读规则」之外，提供两家官方 AI 语音合成引擎（DeepSeek、小米 MiMo），用户只需填 API Key 与音色，不再手写 url 规则或 JS。

## 2. 模块职责

| 路径 | 职责 |
| --- | --- |
| `model/aiTts/AiTtsEngine.kt` | 引擎枚举：id、标题资源、接口地址、音色表、默认音色、单段字数上限；`ai:<id>` 选择值 |
| `model/aiTts/AiTtsConfig.kt` | 从朗读引擎选择值解析 AI 引擎；偏好读写（密钥/音色）；构造 provider |
| `model/aiTts/AiTtsProvider.kt` | provider 契约（`synthesize`、`cacheKey`、`isConfigured`）与 `AiTtsException` |
| `model/aiTts/AiTtsHttp.kt` | 独占的 OkHttp client（显式超时）、HTTP 错误到中文提示的映射、响应体大小保护 |
| `model/aiTts/DeepSeekTtsProvider.kt` | `POST /v1/tools/tts`，直接返回 wav 字节 |
| `model/aiTts/MiMoTtsProvider.kt` | OpenAI 兼容 `POST /v1/chat/completions`，从 JSON 取 base64 音频 |
| `model/aiTts/AiTtsBase64.kt` | 纯 Kotlin base64 解码（避开 `java.util.Base64` 的 API 26 限制与 JVM 单测不可用的 `android.util.Base64`） |
| `ui/book/read/config/AiTtsConfigDialog.kt` | 密钥、音色、试听与保存 |
| `model/ReadAloud.kt` | 解析引擎选择值，持有 `aiTts` provider，启动前校验密钥 |
| `service/HttpReadAloudService.kt` | 每段优先走 provider 合成，其余播放/缓存/进度逻辑不变 |

## 3. 数据流

```
SpeakEngineDialog（AI 条目）
  └─ AppConfig.ttsEngine / Book 配置 = {"title":"...","value":"ai:deepseek"}
ReadAloud.getReadAloudClass()
  ├─ AiTtsConfig.engineOf → AiTtsEngine
  ├─ AiTtsConfig.providerOf → AiTtsProvider（读本机密钥/音色）
  └─ 仍返回 HttpReadAloudService
HttpReadAloudService.getSpeakStream()
  ├─ 有 aiTts：provider.synthesize(text) → ByteArrayInputStream
  └─ 有 httpTTS：原 AnalyzeUrl 规则链路
  → cache/httpTTS/<md5>.mp3（内容为 wav，ExoPlayer 按文件头识别）
```

缓存文件名 = 章节标题 md5 + `md5(缓存键-|-语速-|-正文)`，其中缓存键取 `ai:<引擎>:<音色>`（规则引擎仍取规则 url），因此换音色会自动重新合成。

## 4. 关键决策

1. **复用 `HttpReadAloudService` 而不是新建 Service**：进度、定时、通知、音频焦点、翻章、缓存清理全部继承，改动只落在「取音频流」这一个点上。
2. **只请求 wav**：两家都支持 wav；避免 pcm 需要补 WAV 头、mp3 需要转码。项目里默认百度引擎本来就是 wav 存 `.mp3` 文件并正常播放，说明 ExoPlayer 靠文件头识别。
3. **不支持调速**：DeepSeek 官方无语速参数，MiMo 只能靠自然语言风格指令（非数值），所以 AI 引擎下禁用调速入口，不做「假倍速」。
4. **密钥存偏好**：与 `webDavPassword` 同级做法，不新增加密层；整库备份会把偏好一起导出，帮助文档已提示。
5. **错误分级**：`AiTtsException`（密钥/限流/协议错误）立即暂停并 toast；普通 IO 异常沿用原有「重试到 5 次后暂停 + 静音降级」。
6. **密钥不外泄**：AI 请求的 `Authorization` / `api-key` 头在调试网络日志里被脱敏，避免付费 Key 落库；配置变更通过 `ReadAloud.refreshAiTts()` 在不中断朗读的前提下生效。

## 5. 接入第三家 provider

1. 在 `AiTtsEngine` 增加枚举项（id、标题资源、endpoint、音色表、默认音色、字数上限）。
2. 新建 `XxxTtsProvider : AiTtsProvider`，实现 `synthesize(text): ByteArray`，错误统一抛 `AiTtsException`。
3. 在 `AiTtsConfig.providerOf` 的 `when` 中分支返回。
4. 在 `res/values*/strings.xml` 增加引擎标题字符串，并在 `aiTtsHelp.md` 补充音色与限制。

## 6. 已知限制

- 不做长文本分句与 WAV 拼接，单段超过 4000 字直接报错。
- 整章会被提前顺序合成，未听完的段落也会消耗额度（与既有在线朗读行为一致）。
- 不支持自定义 BaseUrl/模型、MiMo 风格指令、音色克隆。

## 7. 验证方式

- 纯逻辑（引擎解析、请求体、MiMo 响应解析、错误映射）由 `app/src/test/.../model/aiTts/` 的 JVM 单测覆盖，随 CI 的 `testAppMaxDebugUnitTest` 执行。
- 真实音频链路需要真机 + 真实 Key 手工验证（CI 无法覆盖）。
