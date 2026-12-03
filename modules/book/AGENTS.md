# EPUB 与 UMD 解析库开发指南

适用于 `modules/book/`。这是 [Gradle Android library](build.gradle)，由 `:app` 调用。容器数据模型与读写实现在 [epublib](src/main/java/me/ag2s/epublib/) 和 [umdlib](src/main/java/me/ag2s/umdlib/)。

## 按问题追踪读写

| 问题 | 从哪里追踪 |
| --- | --- |
| EPUB 打不开、资源缺失 | App 的 [EpubFile](../../app/src/main/java/io/legado/app/model/localBook/EpubFile.kt) 从文件描述符构建 `AndroidZipFile`，调用 `epub/EpubReader.java` 的 `readEpubLazy`。资源枚举与装载查 `epub/ResourcesLoader.java`，压缩包和条目实现查 `util/zip/`。 |
| EPUB 书目信息、目录错序 | `EpubReader` 定位包描述并调用 `epub/PackageDocumentReader.java`。再根据 EPUB 版本进入 `NCXDocumentV2.java` 或 `NCXDocumentV3.java`。核对 `domain/EpubBook.java` 中的资源、目录与 spine。 |
| 脚注、跨章节跳转、章节正文切分 | 从 App 的 [本地书目录](../../app/src/main/java/io/legado/app/model/localBook/) 追踪 `EpubFile` 与同目录的链接、脚注处理逻辑。先定位问题发生在容器解析后得到的 href，还是 App 消费 href 和 fragment 时。 |
| EPUB 导出、导出进度 | [ExportBookService](../../app/src/main/java/io/legado/app/service/ExportBookService.kt) 构造 `EpubBook`，由 `epub/EpubWriter.java` 写入，进度回调查 `EpubWriterProcessor.java`。 |
| UMD 目录、编码或正文 | App 的 [UmdFile](../../app/src/main/java/io/legado/app/model/localBook/UmdFile.kt) 调用 `umdlib/umd/UmdReader.java`，格式数据位于 `umdlib/domain/`。 |

## 修改与验证

1. EPUB 读取先区分 `readEpub` 与 `readEpubLazy`。App 的惰性读取会在首次打开之后继续访问条目。变更资源加载或文件描述符关闭时，验证打开后翻到尚未加载的章节、读取图片以及退出重开，保留大书的惰性加载行为。
2. 修改目录、路径或锚点时，用合法 EPUB 2、EPUB 3 样本覆盖改动涉及的分支。按问题选带目录层级、相对路径、同文件不同 fragment 或含中文文件名的样本，同时检查目录顺序和跳转目标。修改写入时用原 App 入口导出并重新打开产物，核对章节、封面与图片。改流生命周期时同时核对调用方，正常写入路径上的 `EpubWriter.write` 会关闭 ZIP 输出流。
3. 在 GitHub Actions 核对模块随 App 构建的结果，以及相关单测和 lint。已有 EPUB 路径、脚注与缓存测试位于 [App 本地书测试](../../app/src/test/java/io/legado/app/model/localBook/)。App 导入与阅读场景需要远端运行证据，缺少对应覆盖时标为待验证。
