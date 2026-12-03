# 文件存储 / IO 规范（P0）

> 适用范围：备份恢复、主题包、书目录、缓存目录、所有 `File.write*` / `File.copyTo` 调用。
> 本文件是 [project-rules 覆盖矩阵](./README.md) 标注的 P0 缺口补齐。

## 1. 原子写（红线）

- 配置文件、JSON、备份清单等"写完必须完整"的文件，一律先写同目录临时文件再原子替换：
  ```kotlin
  val tmp = File(path + ".tmp")
  tmp.writeText(content)
  Files.move(tmp.toPath(), File(path).toPath(), REPLACE_EXISTING, ATOMIC_MOVE)
  ```
  参考 `ApplicationThemeManager` 的 `.tmp` 写法。
- **禁止**直接 `File(path).writeText(...)` 覆盖正在被读取的文件——
  写一半崩溃/杀进程会留下截断文件，恢复时表现为"备份损坏 / 配置全丢"。
- 批量写多个文件（主题包、备份包）必须写清单并在恢复前校验；
  恢复方式（合并 / 覆盖）按 `RestorePlan` 策略执行，缺条目不删已有数据。

## 2. IO 线程

- 文件读写禁止在主线程；用 `Dispatchers.IO` 或投递到 `globalExecutor`。
- 大文件（整本缓存、导出 TXT/EPUB）用流式读写，禁止 `readText()` / `readBytes()` 整块进内存。
- 多文件扫描按目录批量处理，禁止对每个文件都切一次线程。

## 3. 文件句柄与临时文件

- `FileInputStream` / `ZipInputStream` / `RandomAccessFile` 用 `use { }` 包裹，
  异常路径也必须关闭。
- 临时文件写在目标同目录（保证 `ATOMIC_MOVE` 生效），命名带 `.tmp` 后缀；
  写入失败时删除临时文件，禁止遗留。
- 缓存目录以书为单位，移出书架时连同缓存目录一起删（见 updateLog 2026/11/21），
  避免清单残留导致 `clearInvalidCache` 跳过。

## 4. 跨进程/跨版本兼容

- 备份包必须带清单与版本号；恢复前校验完整性，恢复前自动生成快照（保留 3 份）。
- 本地和 WebDAV 恢复应按导入操作建立独立暂存区，预览期间避免占用备份目录。解压前约束路径和条目数量，解压时检查实际流量与条目 CRC。目前单包压缩数据上限为 16 GiB，展开上限为 32 GiB，最多 25 万个条目。顶层 JSON/XML 单项上限为 32 MiB，清单读取上限为 8 MiB。数据库写入和章节回填共用备份工作区锁及 Room 事务。
- 跨大版本升级要考虑格式兼容；无法兼容时提供迁移向导或明确报错，禁止静默丢数据。
- 文件名含 `/ \ : * |` 等非法字符时替换为同形全角字符（见 updateLog 2026/11/7），
  避免导出失败或多出子目录。
- 金币主题包恢复时自定义图标指向旧包名目录的，要按当前包名重新定位并回退内置图标，
  禁止因无权限崩溃。
