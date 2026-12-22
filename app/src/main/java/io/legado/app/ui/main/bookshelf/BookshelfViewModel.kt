package io.legado.app.ui.main.bookshelf

import android.app.Application
import androidx.lifecycle.MutableLiveData
import com.google.gson.stream.JsonWriter
import io.legado.app.R
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.data.repository.BookshelfImportRepository
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.book.BookshelfImportEntry
import io.legado.app.help.book.ImportOutcome
import io.legado.app.help.book.ImportSummary
import io.legado.app.help.book.UnmatchedPlaceholder
import io.legado.app.help.book.distinctEntries
import io.legado.app.help.book.toImportSummary
import io.legado.app.help.config.AppConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.http.decompressed
import io.legado.app.help.http.newCallResponseBody
import io.legado.app.help.http.okHttpClient
import io.legado.app.help.http.text
import io.legado.app.model.analyzeRule.AnalyzeUrl
import io.legado.app.model.webBook.WebBook
import io.legado.app.utils.FileUtils
import io.legado.app.utils.GSON
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.fromJsonArray
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.isJsonArray
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.util.concurrent.atomic.AtomicInteger

/**
 * 书架ViewModel
 * 处理书架相关的业务逻辑，包括书籍的导入、导出等功能
 */
class BookshelfViewModel(application: Application) : BaseViewModel(application) {
    /** 添加书籍进度LiveData，-1表示完成 */
    val addBookProgressLiveData = MutableLiveData(-1)
    /** 添加书籍的协程任务 */
    var addBookJob: Coroutine<*>? = null
    /** 书单导入进度LiveData，-1表示结束 */
    val importProgressLiveData = MutableLiveData(-1)
    /** 书单导入汇总LiveData，界面展示一次后置空避免重复弹窗 */
    val importResultLiveData = MutableLiveData<ImportSummary?>()
    /** 书单导入的协程任务 */
    var importJob: Coroutine<*>? = null
    /** 占位书自动补全的协程任务（防抖用） */
    private var rematchJob: Coroutine<*>? = null

    private val importRepository = BookshelfImportRepository(
        appDb.bookDao, appDb.bookGroupDao, appDb.bookSourceDao,
    )

    /**
     * 通过URL添加书籍
     * 支持批量添加，每行一个URL
     * 会自动识别书源并获取书籍信息
     * @param bookUrls 书籍URL列表，支持多行
     */
    fun addBookByUrl(bookUrls: String) {
        var successCount = 0
        addBookJob = execute {
            val hasBookUrlPattern: List<BookSourcePart> by lazy {
                appDb.bookSourceDao.hasBookUrlPattern
            }
            val urls = bookUrls.split("\n")
            for (url in urls) {
                val bookUrl = url.trim()
                if (bookUrl.isEmpty()) continue
                if (appDb.bookDao.getBook(bookUrl) != null) {
                    successCount++
                    continue
                }
                val baseUrl = NetworkUtils.getBaseUrl(bookUrl) ?: continue
                var source: BookSource? = null
                val urlMatcher = AnalyzeUrl.paramPattern.matcher(bookUrl)
                if (urlMatcher.find()) { //指定书源
                    val origin = GSON.fromJsonObject<AnalyzeUrl.UrlOption>(
                        bookUrl.substring(urlMatcher.end())
                    ).getOrNull()?.getOrigin()
                    try {
                        origin?.let {
                            appDb.bookSourceDao.getBookSource(it)?.let { bs ->
                                if (bookUrl.matches(bs.bookUrlPattern!!.toRegex())) {
                                    source = bs
                                }
                            }
                        }
                    } catch (_: Exception) {
                    }
                }
                if (source == null) { //根据域名找书源
                    source = appDb.bookSourceDao.getBookSourceAddBook(baseUrl)
                }
                if (source == null) {
                    for (bookSource in hasBookUrlPattern) { //在所有启用的书源中查找
                        try {
                            val bs = bookSource.getBookSource()!!
                            if (bookUrl.matches(bs.bookUrlPattern!!.toRegex())) {
                                source = bs
                                break
                            }
                        } catch (_: Exception) {
                        }
                    }
                }
                val bookSource = source ?: continue
                val book = Book(
                    bookUrl = bookUrl,
                    origin = bookSource.bookSourceUrl,
                    originName = bookSource.bookSourceName
                )
                kotlin.runCatching {
                    WebBook.getBookInfoAwait(bookSource, book)
                }.onSuccess {
                    val dbBook = appDb.bookDao.getBook(it.name, it.author)
                    if (dbBook != null) {
                        val toc = WebBook.getChapterListAwait(bookSource, it).getOrThrow()
                        dbBook.migrateTo(it, toc)
                        appDb.bookDao.insert(it)
                        appDb.bookChapterDao.insert(*toc.toTypedArray())
                    } else {
                        it.order = appDb.bookDao.minOrder - 1
                        it.save()
                    }
                    successCount++
                    addBookProgressLiveData.postValue(successCount)
                }
            }
        }.onSuccess {
            if (successCount > 0) {
                context.toastOnUi(R.string.success)
            } else {
                context.toastOnUi("添加网址失败")
            }
        }.onError {
            AppLog.put("添加网址出错\n${it.localizedMessage}", it, true)
        }.onFinally {
            addBookProgressLiveData.postValue(-1)
        }
    }

    /**
     * 导出书架书籍到JSON文件
     * 将书籍信息（书名、作者、简介）导出为JSON数组格式的文件
     * @param books 要导出的书籍列表
     * @param success 导出成功回调，返回File对象
     */
    fun exportBookshelf(books: List<Book>?, success: (file: File) -> Unit) {
        execute {
            books?.let {
                val path = "${context.filesDir}/books.json"
                FileUtils.delete(path)
                val file = FileUtils.createFileWithReplace(path)
                FileOutputStream(file).use { out ->
                    val writer = JsonWriter(OutputStreamWriter(out, "UTF-8"))
                    writer.setIndent("  ")
                    writer.beginArray()
                    books.forEach {
                        val bookMap = hashMapOf<String, String?>()
                        bookMap["name"] = it.name
                        bookMap["author"] = it.author
                        bookMap["intro"] = it.getDisplayIntro()
                        GSON.toJson(bookMap, bookMap::class.java, writer)
                    }
                    writer.endArray()
                    writer.close()
                }
                file
            } ?: throw NoStackTraceException("书籍不能为空")
        }.onSuccess {
            success(it)
        }.onError {
            context.toastOnUi("导出书籍出错\n${it.localizedMessage}")
        }
    }

    /**
     * 导入书架书籍
     * 支持从URL导入或直接输入JSON字符串
     * @param str URL地址或JSON字符串
     * @param groupId 导入后添加到指定分组，0表示不分组
     */
    fun importBookshelf(str: String, groupId: Long) {
        execute {
            val text = str.trim()
            when {
                text.isAbsUrl() -> {
                    okHttpClient.newCallResponseBody {
                        url(text)
                    }.decompressed().text().let {
                        importBookshelf(it, groupId)
                    }
                }

                text.isJsonArray() -> {
                    importBookshelfByJson(text, groupId)
                }

                else -> {
                    throw NoStackTraceException("格式不对")
                }
            }
        }.onError {
            context.toastOnUi(it.localizedMessage ?: "ERROR")
        }
    }

    /**
     * 通过JSON导入书籍到书架
     * 解析JSON数组，按书名+作者在启用书源中精确匹配：
     * 匹配成功直接落库；无匹配书源的以占位书落库并归入「无匹配」分组，不静默丢弃；
     * 已在书架的实书跳过，已有占位的现场重搜（命中即原位升级）。
     * 全部处理完成后经 [importResultLiveData] 发出汇总，由界面弹窗展示（不再逐本弹错误）。
     * @param json JSON格式的书籍列表
     * @param groupId 导入后添加到指定分组，0表示不分组
     */
    private fun importBookshelfByJson(json: String, groupId: Long) {
        importJob = execute {
            val entries = GSON.fromJsonArray<Map<String, String?>>(json).getOrThrow().map { bookInfo ->
                BookshelfImportEntry(
                    name = bookInfo["name"] ?: "",
                    author = bookInfo["author"] ?: "",
                    intro = bookInfo["intro"],
                )
            }
            val (uniqueEntries, duplicateCount) = entries.distinctEntries()
            val sources = importRepository.enabledSourceParts()
            val semaphore = Semaphore(AppConfig.threadCount.coerceAtLeast(1))
            val processed = AtomicInteger(0)
            val outcomes = ArrayList<ImportOutcome>(uniqueEntries.size)
            // 限制同时驻留的数据库实体及等待搜索的协程数量，保留原有进度和占位升级流程。
            for (batch in uniqueEntries.chunked(500)) {
                val existing = importRepository.findBooks(batch.map { it.name })
                val results = batch.map { entry ->
                    async {
                        semaphore.withPermit {
                            val book = existing[entry.name to entry.author]
                            val outcome = importOneEntry(entry, sources, groupId, book)
                            importProgressLiveData.postValue(processed.incrementAndGet())
                            outcome
                        }
                    }
                }.awaitAll()
                outcomes.addAll(results)
            }
            finalizeImport(outcomes, duplicateCount)
        }.onStart {
            importProgressLiveData.postValue(0)
        }.onSuccess { summary ->
            importResultLiveData.postValue(summary)
            AppLog.put(
                "书单导入完成：共${summary.total}本，导入${summary.imported}，" +
                    "占位${summary.unmatchedTotal}，已在书架${summary.exists}，无效${summary.invalid}"
            )
        }.onError {
            context.toastOnUi("书单导入失败\n${it.localizedMessage ?: "ERROR"}")
        }.onFinally {
            importProgressLiveData.postValue(-1)
        }
    }

    /**
     * 处理单条书单条目：已在书架→跳过；匹配到书源→落库/待升级；无匹配→新建或保持占位
     */
    private suspend fun importOneEntry(
        entry: BookshelfImportEntry,
        sources: List<BookSourcePart>,
        groupId: Long,
        existing: Book?,
    ): ImportOutcome {
        if (entry.name.isEmpty()) return ImportOutcome.Invalid
        if (existing != null && !existing.isUnmatchedPlaceholder) {
            return ImportOutcome.Exists
        }
        val matched = findMatchedBook(sources, entry.name, entry.author)
        return when {
            matched == null ->
                if (existing == null) ImportOutcome.PlaceholderNew(entry)
                else ImportOutcome.PlaceholderKept

            existing == null -> {
                if (groupId > 0) {
                    matched.group = matched.group or groupId
                }
                importRepository.insertBook(matched)
                ImportOutcome.Imported
            }

            else -> ImportOutcome.PlaceholderUpgraded(matched, existing)
        }
    }

    /** 逐源精确搜索，返回首个命中的书籍；全部未命中返回 null */
    private suspend fun findMatchedBook(
        sources: List<BookSourcePart>,
        name: String,
        author: String,
    ): Book? {
        for (source in sources) {
            val bookSource = source.getBookSource() ?: continue
            val book = WebBook.preciseSearchAwait(bookSource, name, author).getOrNull() ?: continue
            return book
        }
        return null
    }

    /**
     * 汇总落库与统计：按需建「无匹配」组并落占位书、原位升级既有占位，折算导入汇总
     */
    private suspend fun finalizeImport(
        outcomes: List<ImportOutcome>,
        duplicateCount: Int,
    ): ImportSummary {
        val all = outcomes + List(duplicateCount) { ImportOutcome.Exists }
        val placeholderNews = all.filterIsInstance<ImportOutcome.PlaceholderNew>()
        val placeholderUpgrades = all.filterIsInstance<ImportOutcome.PlaceholderUpgraded>()
        val unmatchedGroupId = when {
            placeholderNews.isNotEmpty() -> importRepository.ensureUnmatchedGroup()
            placeholderUpgrades.isNotEmpty() -> importRepository.getUnmatchedGroupId()
            else -> null
        }
        for (batch in placeholderNews.chunked(500)) {
            importRepository.savePlaceholders(batch.map { outcome ->
                val entry = outcome.entry
                UnmatchedPlaceholder.createBook(
                    entry.name, entry.author, entry.intro, unmatchedGroupId ?: 0L,
                )
            })
        }
        placeholderUpgrades.forEach { outcome ->
            // 组行意外缺失时传 0L 不清位：位残留无害，组缺失时书籍落在未分组视图
            val newBook = UnmatchedPlaceholder.upgradedBook(
                outcome.matched, outcome.placeholder, unmatchedGroupId ?: 0L,
            )
            importRepository.replacePlaceholder(outcome.placeholder, newBook)
        }
        return all.toImportSummary(unmatchedGroupId)
    }

    /**
     * 书源库变化后自动补全占位书：对全部占位重搜，命中即原位升级出「无匹配」分组。
     * 防抖 + 书源库签名比对，避免粘性事件与批量书源导入导致的重复扫描。
     */
    fun onSourceLibraryChanged() {
        rematchJob?.cancel()
        rematchJob = execute {
            delay(3000)
            val currentSignature = importRepository.sourceLibrarySignature()
            if (currentSignature == AppConfig.unmatchedRematchSignature) {
                return@execute
            }
            val placeholders = importRepository.unmatchedPlaceholders()
            if (placeholders.isEmpty()) {
                AppConfig.unmatchedRematchSignature = currentSignature
                return@execute
            }
            val sources = importRepository.enabledSourceParts()
            val semaphore = Semaphore(AppConfig.threadCount)
            val matches = placeholders.map { placeholder ->
                async {
                    semaphore.withPermit {
                        findMatchedBook(sources, placeholder.name, placeholder.author)
                    }
                }
            }.awaitAll()
            val groupId = importRepository.getUnmatchedGroupId()
            var upgradedCount = 0
            matches.forEachIndexed { index, matched ->
                val placeholder = placeholders[index]
                val newBook = matched ?: return@forEachIndexed
                // 组行意外缺失时传 0L 不清位：书籍落在未分组视图，不丢书
                importRepository.replacePlaceholder(
                    placeholder,
                    UnmatchedPlaceholder.upgradedBook(newBook, placeholder, groupId ?: 0L),
                )
                upgradedCount++
            }
            AppConfig.unmatchedRematchSignature = currentSignature
            if (upgradedCount > 0) {
                context.toastOnUi(context.getString(R.string.unmatched_rematch_done, upgradedCount))
                AppLog.put("无匹配占位自动补全 ${upgradedCount} 本")
            }
        }.onError {
            AppLog.put("占位书自动补全失败\n${it.localizedMessage}", it)
        }
    }

}
