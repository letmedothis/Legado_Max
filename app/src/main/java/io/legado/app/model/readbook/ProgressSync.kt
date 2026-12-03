package io.legado.app.model.readbook

import io.legado.app.constant.AppLog
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookProgress
import io.legado.app.help.AppWebDav
import io.legado.app.help.book.update
import io.legado.app.help.config.AppConfig
import io.legado.app.help.coroutine.Coroutine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * 阅读进度同步：负责 WebDAV 上传与拉取比对。
 *
 * 从 [io.legado.app.model.ReadBook] 中抽出。行为与原实现逐字一致：
 * - 上传在注入的 [scope] 上于 IO 线程执行，成功后更新书籍；
 * - 同步先拉取，按"本地快则上传 / 服务器快则回调新进度 / 一致则回调同步成功"三分支处理。
 */
interface ProgressSync {
    fun uploadProgress(book: Book?, toast: Boolean = false, successAction: (() -> Unit)? = null)

    fun syncProgress(
        book: Book?,
        newProgressAction: ((progress: BookProgress) -> Unit)? = null,
        uploadSuccessAction: (() -> Unit)? = null,
        syncSuccessAction: (() -> Unit)? = null
    )
}

/**
 * [ProgressSync] 的默认实现。
 *
 * @param scope 承载上传协程的作用域。传入 [io.legado.app.model.ReadBook] 的 scope
 *  即可保持原有"换书/退出时 cancelChildren 一并取消上传"的行为；
 *  测试时传入测试 scope 即可隔离，无需真实 WebDAV。
 */
class WebDavProgressSync(private val scope: CoroutineScope) : ProgressSync {

    override fun uploadProgress(
        book: Book?,
        toast: Boolean,
        successAction: (() -> Unit)?
    ) {
        book ?: return
        scope.launch(IO) {
            AppWebDav.uploadBookProgress(book, toast) {
                successAction?.invoke()
            }
            ensureActive()
            book.update()
        }
    }

    override fun syncProgress(
        book: Book?,
        newProgressAction: ((progress: BookProgress) -> Unit)?,
        uploadSuccessAction: (() -> Unit)?,
        syncSuccessAction: (() -> Unit)?
    ) {
        if (!AppConfig.syncBookProgress) return
        book ?: return
        Coroutine.async {
            AppWebDav.getBookProgress(book)
        }.onError {
            AppLog.put("拉取阅读进度失败", it)
        }.onSuccess { progress ->
            if (progress == null || progress.durChapterIndex < book.durChapterIndex ||
                (progress.durChapterIndex == book.durChapterIndex
                        && progress.durChapterPos < book.durChapterPos)
            ) {
                // 服务器没有进度或者进度比服务器快，上传现有进度
                Coroutine.async {
                    AppWebDav.uploadBookProgress(BookProgress(book), uploadSuccessAction)
                    book.update()
                }
            } else if (progress.durChapterIndex > book.durChapterIndex ||
                progress.durChapterPos > book.durChapterPos
            ) {
                // 进度比服务器慢，执行传入动作
                newProgressAction?.invoke(progress)
            } else {
                syncSuccessAction?.invoke()
            }
        }
    }
}
