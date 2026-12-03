package io.legado.app.model.readbook

import io.legado.app.constant.AppConst
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.readRecord.ReadRecordSource
import io.legado.app.help.config.AppConfig
import io.legado.app.model.ReadSessionRecorder
import io.legado.app.service.BaseReadAloudService

/**
 * 阅读会话状态：负责"打开一本书之后的计时与阅读记录落库"。
 *
 * 从 [io.legado.app.model.ReadBook] 中抽出，使计时语义可独立测试，
 * 也避免 ReadBook 继续承担第 5 项职责。实现不持有协程 Scope，所有方法同步执行；
 * 实际写库由 [ReadSessionRecorder] 投递到串行执行器。
 */
interface ReadingSession {
    /** 本次打开阅读的起始时间，翻页心跳会刷新它 */
    var readStartTime: Long

    /** 阅读开始/恢复：开启一条未落库会话 */
    fun markReadStart(book: Book, durChapterPos: Int, now: Long = System.currentTimeMillis())

    /**
     * 翻页心跳：只延长内存中的打开会话，不逐页写库。
     * 朗读服务正在播放当前书时跳过，避免把听书会话改写成 TEXT 会话。
     */
    fun onReadTick(
        book: Book,
        durChapterPos: Int,
        now: Long = System.currentTimeMillis()
    )

    /** 暂停/退出：落库当前会话 */
    fun flush()
}

/**
 * 计算本次翻页心跳的字数增量。
 *
 * 同一章内用"当前位置 - 上次记录位置"；跨章（含首次记录）只计当前章已读字数，
 * 避免把上一章剩余字数重复计入。负值一律按 0 处理（翻页回退、进度回跳）。
 */
internal fun wordsDelta(
    durChapterIndex: Int,
    durChapterPos: Int,
    readRecordChapterIndex: Int,
    readRecordChapterPos: Int
): Long = if (durChapterIndex == readRecordChapterIndex) {
    (durChapterPos - readRecordChapterPos).coerceAtLeast(0).toLong()
} else {
    durChapterPos.coerceAtLeast(0).toLong()
}

/**
 * [ReadingSession] 的默认实现。
 *
 * 依赖的 [ReadSessionRecorder] / [AppConfig] / [BaseReadAloudService] 均为进程级单例，
 * 因此直接引用，不做构造注入（与项目当前 DI 风格一致，见 docs/project-rules/repository-rules.md §2）。
 */
class DefaultReadingSession : ReadingSession {

    override var readStartTime: Long = System.currentTimeMillis()

    private var readRecordChapterIndex = -1
    private var readRecordChapterPos = 0

    override fun markReadStart(book: Book, durChapterPos: Int, now: Long) {
        if (!AppConfig.enableReadRecord) return
        readStartTime = now
        readRecordChapterIndex = book.durChapterIndex
        this.readRecordChapterPos = durChapterPos
        ReadSessionRecorder.onReadStart(
            deviceId = AppConst.androidId,
            bookName = book.name,
            bookAuthor = book.author,
            chapterTitle = book.durChapterTitle.orEmpty(),
            source = ReadRecordSource.TEXT.name,
            now = now
        )
    }

    override fun onReadTick(book: Book, durChapterPos: Int, now: Long) {
        if (!AppConfig.enableReadRecord) return
        if (BaseReadAloudService.isPlay() && BaseReadAloudService.isActiveBook(book.bookUrl)) {
            return
        }
        readStartTime = now
        // 与原实现一致：章节比较取 book.durChapterIndex（已落库的章节），位置取实时进度。
        val currentChapter = book.durChapterIndex
        val delta = wordsDelta(
            currentChapter, durChapterPos, readRecordChapterIndex, readRecordChapterPos
        )
        ReadSessionRecorder.onReadTick(
            deviceId = AppConst.androidId,
            bookName = book.name,
            bookAuthor = book.author,
            chapterTitle = book.durChapterTitle.orEmpty(),
            source = ReadRecordSource.TEXT.name,
            wordsDelta = delta,
            now = now
        )
        readRecordChapterIndex = currentChapter
        readRecordChapterPos = durChapterPos
    }

    override fun flush() {
        if (!AppConfig.enableReadRecord) return
        ReadSessionRecorder.flush()
    }
}
