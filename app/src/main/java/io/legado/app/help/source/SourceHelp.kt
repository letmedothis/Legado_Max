package io.legado.app.help.source

import android.content.Intent
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import io.legado.app.constant.EventBus
import io.legado.app.constant.SourceType
import io.legado.app.data.appDb
import io.legado.app.data.entities.BaseSource
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.data.entities.RssSource
import io.legado.app.help.AppCacheManager
import io.legado.app.help.config.SourceConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.model.AudioPlay
import io.legado.app.model.ReadBook
import io.legado.app.model.ReadManga
import io.legado.app.model.VideoPlay
import io.legado.app.service.VideoPlayService
import io.legado.app.ui.video.VideoPlayerActivity
import io.legado.app.utils.EncoderUtils
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.postEvent
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import splitties.init.appCtx
import io.legado.app.constant.PreferKey
import io.legado.app.utils.removePref

object SourceHelp {

    private val list18Plus by lazy {
        try {
            return@lazy String(appCtx.assets.open("18PlusList.txt").readBytes())
                .splitNotBlank("\n").map {
                    EncoderUtils.base64Decode(it)
                }.toHashSet()
        } catch (_: Exception) {
            return@lazy emptySet()
        }
    }

    fun getSource(key: String?): BaseSource? {
        key ?: return null
        if (ReadBook.bookSource?.bookSourceUrl == key) {
            return ReadBook.bookSource
        } else if (AudioPlay.bookSource?.bookSourceUrl == key) {
            return AudioPlay.bookSource
        } else if (ReadManga.bookSource?.bookSourceUrl == key) {
            return ReadManga.bookSource
        } else if (VideoPlay.source?.getKey() == key) {
            return VideoPlay.source
        }
        return appDb.bookSourceDao.getBookSource(key)
            ?: appDb.rssSourceDao.getByKey(key)
    }

    fun getSource(key: String?, @SourceType.Type type: Int): BaseSource? {
        key ?: return null
        return when (type) {
            SourceType.book -> appDb.bookSourceDao.getBookSource(key)
            SourceType.rss -> appDb.rssSourceDao.getByKey(key)
            else -> null
        }
    }

    fun deleteSource(key: String, @SourceType.Type type: Int) {
        when (type) {
            SourceType.book -> deleteBookSource(key)
            SourceType.rss -> deleteRssSource(key)
        }
    }

    fun deleteBookSourceParts(sources: List<BookSourcePart>) {
        appDb.runInTransaction {
            val fullSources = sources.mapNotNull { appDb.bookSourceDao.getBookSource(it.bookSourceUrl) }
            SourceRecycleBinHelp.recycleBookSources(fullSources)
            sources.forEach {
                deleteBookSourceInternal(it.bookSourceUrl)
            }
        }
        AppCacheManager.clearSourceVariables()
    }

    fun deleteBookSources(sources: List<BookSource>) {
        appDb.runInTransaction {
            SourceRecycleBinHelp.recycleBookSources(sources)
            sources.forEach {
                deleteBookSourceInternal(it.bookSourceUrl)
            }
        }
        AppCacheManager.clearSourceVariables()
    }

    private fun deleteBookSourceInternal(key: String) {
        appDb.bookSourceDao.delete(key)
        appDb.cacheDao.deleteSourceVariables(key)
        SourceConfig.removeSource(key)
        // 清理发现页布局记忆
        appCtx.removePref("${PreferKey.exploreGridMode}_${key}")
        appCtx.removePref("${PreferKey.exploreShowColumnWaterfall}_${key}")
        appCtx.removePref("${PreferKey.exploreShowColumn}_${key}")
        appCtx.removePref("${PreferKey.exploreShowCategoryTab}_${key}")
        appCtx.removePref("${PreferKey.exploreShowPreload}_${key}")
        // 清理跳转确认记忆
        OpenUrlConfirmMemory.forget(appCtx, key)
        // 书源库变化通知：书单导入的无匹配占位书据此自动补全
        postEvent(EventBus.BOOK_SOURCE_LIBRARY_CHANGED, "")
    }

    fun deleteBookSource(key: String) {
        appDb.runInTransaction {
            appDb.bookSourceDao.getBookSource(key)?.let {
                SourceRecycleBinHelp.recycleBookSources(listOf(it))
            }
            deleteBookSourceInternal(key)
        }
        AppCacheManager.clearSourceVariables()
    }

    /**
     * 合并同站点的书源版本：被新版替代的旧源进回收站并清理，
     * 名下书籍改挂到保留版本地址，避免合并后书籍丢源。
     *
     * 必须在保留版本落库之后再调用：顺序反了，中途失败会留下“旧版已删、新版未存”的空档。
     * 保留版本不在库里时（例如 18+ 书源被拒绝导入）整组跳过，合并不能变成凭空删源。
     *
     * @param groups 保留版本地址 → 它替代的旧版本地址
     * @return 实际并入的旧版本数
     */
    fun mergeBookSources(groups: Map<String, List<String>>): Int {
        if (groups.isEmpty()) return 0
        var merged = 0
        appDb.runInTransaction {
            groups.forEach { (survivorUrl, supersededUrls) ->
                if (!appDb.bookSourceDao.has(survivorUrl)) return@forEach
                supersededUrls.distinct().forEach { oldUrl ->
                    if (oldUrl == survivorUrl) return@forEach
                    val oldSource = appDb.bookSourceDao.getBookSource(oldUrl) ?: return@forEach
                    SourceRecycleBinHelp.recycleBookSources(listOf(oldSource))
                    deleteBookSourceInternal(oldUrl)
                    appDb.bookDao.updateOrigin(oldUrl, survivorUrl)
                    merged++
                }
            }
        }
        if (merged > 0) {
            AppCacheManager.clearSourceVariables()
        }
        return merged
    }

    fun deleteRssSources(sources: List<RssSource>) {
        appDb.runInTransaction {
            SourceRecycleBinHelp.recycleRssSources(sources)
            sources.forEach {
                deleteRssSourceInternal(it.sourceUrl)
            }
        }
        AppCacheManager.clearSourceVariables()
    }

    private fun deleteRssSourceInternal(key: String) {
        appDb.rssSourceDao.delete(key)
        appDb.rssArticleDao.delete(key)
        appDb.cacheDao.deleteSourceVariables(key)
        // 清理跳转确认记忆
        OpenUrlConfirmMemory.forget(appCtx, key)
    }

    fun deleteRssSource(key: String) {
        appDb.runInTransaction {
            appDb.rssSourceDao.getByKey(key)?.let {
                SourceRecycleBinHelp.recycleRssSources(listOf(it))
            }
            deleteRssSourceInternal(key)
        }
        AppCacheManager.clearSourceVariables()
    }

    fun enableSource(key: String, @SourceType.Type type: Int, enable: Boolean) {
        when (type) {
            SourceType.book -> {
                appDb.bookSourceDao.enable(key, enable)
                // 书源启停影响可用书源集合：通知占位书自动补全
                postEvent(EventBus.BOOK_SOURCE_LIBRARY_CHANGED, "")
            }
            SourceType.rss -> appDb.rssSourceDao.enable(key, enable)
        }
    }

    fun insertRssSource(vararg rssSources: RssSource) {
        val rssSourcesGroup = rssSources.groupBy {
            is18Plus(it.sourceUrl)
        }
        rssSourcesGroup[true]?.forEach {
            appCtx.toastOnUi("${it.sourceName}是18+网址,禁止导入.")
        }
        rssSourcesGroup[false]?.let {
            appDb.rssSourceDao.insert(*it.toTypedArray())
        }
    }

    fun insertBookSource(vararg bookSources: BookSource) {
        val bookSourcesGroup = bookSources.groupBy {
            is18Plus(it.bookSourceUrl)
        }
        bookSourcesGroup[true]?.forEach {
            appCtx.toastOnUi("${it.bookSourceName}是18+网址,禁止导入.")
        }
        bookSourcesGroup[false]?.let {
            appDb.bookSourceDao.insert(*it.toTypedArray())
            // 书源库变化通知：书单导入的无匹配占位书据此自动补全
            postEvent(EventBus.BOOK_SOURCE_LIBRARY_CHANGED, "")
        }
        Coroutine.async {
            adjustSortNumber()
        }
    }

    private fun is18Plus(url: String?): Boolean {
        if (list18Plus.isEmpty()) {
            return false
        }
        url ?: return false
        val baseUrl = NetworkUtils.getBaseUrl(url) ?: return false
        kotlin.runCatching {
            val host = baseUrl.split("//", ".").let {
                if (it.size > 2) "${it[it.lastIndex - 1]}.${it.last()}" else return false
            }
            return list18Plus.contains(host)
        }
        return false
    }

    /**
     * 调整排序序号
     */
    fun adjustSortNumber() {
        if (
            appDb.bookSourceDao.maxOrder > 99999
            || appDb.bookSourceDao.minOrder < -99999
            || appDb.bookSourceDao.hasDuplicateOrder
        ) {
            val sources = appDb.bookSourceDao.allPart
            sources.forEachIndexed { index, bookSource ->
                bookSource.customOrder = index
            }
            appDb.bookSourceDao.upOrder(sources)
        }
    }

    fun openVideoPlayer(source: BaseSource?, url: String, title: String, isFloat: Boolean) {
        if (isFloat) {
            val intent = Intent(appCtx, VideoPlayService::class.java).apply {
                putExtra("videoUrl", url)
                putExtra("videoTitle", title)
                putExtra("sourceKey", source?.getKey())
                putExtra("sourceType", source?.getSourceType())
            }
            ContextCompat.startForegroundService(appCtx, intent)
        } else {
            appCtx.startActivity<VideoPlayerActivity> {
                putExtra("videoUrl", url)
                putExtra("videoTitle", title)
                putExtra("sourceKey", source?.getKey())
                putExtra("sourceType", source?.getSourceType())
            }
        }
    }

}
