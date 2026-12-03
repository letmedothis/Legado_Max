# 全局单例规范（P0）

> 适用范围：`model/ReadBook`、`model/CacheBook`、`model/AudioPlay`、`model/VideoPlay`、`model/ReadManga`，
> 以及任何 `object Xxx : CoroutineScope by ...` 的进程级状态持有者。
> 背景：`docs/archive/代码耦合度、复杂度、修改难度最高的几个文件.md` 将这些类定性为 god object /
> anti-pattern 复制。规范不改变存量代码，但新代码禁止延续。

## 1. 何时允许全局单例

- 只允许"进程级唯一且无生命周期"的状态：配置快照、纯工具类。
- 阅读/播放态**不该**是全局单例；它们有明确的"打开 → 关闭"生命周期。
  存量单例是历史包袱，按"谁动谁改"逐步收敛，不做大爆炸重构（见 repository-rules §4）。

## 2. 协程 Scope（红线）

- **禁止新增 `object X : CoroutineScope by MainScope()` / `CoroutineScope(SupervisorJob() + ...)`**。
- 存量单例的 scope 必须在"关闭书 / 退出页面"时 `cancelChildren()`，禁止让任务活到进程死亡。
- 新组件按宿主取 scope：`ViewModel` → `viewModelScope`，`Service` → `lifecycleScope`，
  Application 级后台任务 → WorkManager（见 coroutine-rules §2 规则 3）。
- 门面拆分（如 ReadBook → ReadingSession / ProgressSync）时，scope 由门面持有并注入子组件，
  保证取消语义不散落。

## 3. 状态持有与线程安全

- 可变状态必须在文档中写明"由哪个线程写、哪个线程读"。跨线程集合用
  `ConcurrentHashMap` / `ConcurrentHashMap.newKeySet()`，禁止裸 `mutableSetOf` 跨协程共享。
- 同一逻辑对象的多个字段（如 `durChapterIndex` 与 `durChapterPos`）的复合更新要在同一临界区，
  禁止分别 `@Synchronized` 后再拼装（会出现中间态被读到）。
- 数据实体（Room Entity）禁止反向依赖 model 单例。需要清理阅读态时，由调用方显式调用门面方法
  （示例：`ReadBook.clearIfReading(url)`），Entity 保持纯数据。

## 4. 初始化与资源释放

- 单例持有文件句柄、WebView、下载任务的，必须提供成对的 `release()`/`close()`，
  并在宿主退出路径调用；禁止只申请不释放。
- 换书 / 换源时必须清理上一本书的缓存态与任务集合，避免污染下一本。
- 恢复进程（Activity 重建）时，单例状态要能被重建，不得假设进程内状态一直有效。
