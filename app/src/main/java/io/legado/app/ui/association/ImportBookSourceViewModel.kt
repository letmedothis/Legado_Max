package io.legado.app.ui.association

import android.app.Application
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.MutableLiveData
import io.legado.app.R
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppLog
import io.legado.app.constant.AppPattern
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.data.repository.BookSourceVersionRepository
import io.legado.app.domain.model.SameSiteDecision
import io.legado.app.domain.model.SameSiteJudgement
import io.legado.app.domain.model.SameSiteMergePlanner
import io.legado.app.domain.model.SourceVersion
import io.legado.app.domain.model.SourceVersionRelation
import io.legado.app.domain.model.SourceVersionRule
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.book.ContentProcessor
import io.legado.app.help.config.AppConfig
import io.legado.app.help.http.decompressed
import io.legado.app.help.http.newCallResponseBody
import io.legado.app.help.http.okHttpClient
import io.legado.app.help.source.SourceHelp
import io.legado.app.model.RuleUpdate
import io.legado.app.utils.inputStream
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.isUri
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.toastOnUi
import java.io.StringReader

/** 导入列表里一条书源相对本地书源的状态，决定条目上的文字提示 */
enum class ImportSourceState(@StringRes val label: Int) {
    /** 本地没有同站点的书源 */
    NEW(R.string.import_state_new),

    /** 同地址的本地版本更旧 */
    UPDATE(R.string.import_state_update),

    /** 同地址的本地版本更新时间相同或没有更新时间 */
    EXIST(R.string.import_state_exist),

    /** 同地址的本地版本更新：再导入就是旧版覆盖新版 */
    LOCAL_NEWER(R.string.import_state_local_newer),

    /** 同站点里这条最新，导入后替代本地旧版 */
    MERGE(R.string.import_state_merge),

    /** 同地址的本地版本更旧，同站点还有其他旧版一并合并 */
    UPDATE_MERGE(R.string.import_state_update_merge),

    /** 同站点的本地版本不比这条旧，保留本地 */
    KEEP_LOCAL(R.string.import_state_keep_local),

    /** 同一批导入里已有更新的同站点版本 */
    OLDER_IMPORT(R.string.import_state_older_import),

    /** 有版本缺更新时间，判断不了 */
    UNDECIDED(R.string.import_state_undecided),
}

class ImportBookSourceViewModel(app: Application) : BaseViewModel(app) {
    var isAddGroup = false
    var groupName: String? = null
    val errorLiveData = MutableLiveData<String>()
    val successLiveData = MutableLiveData<Int>()

    val allSources = arrayListOf<BookSource>()
    val checkSources = arrayListOf<BookSourcePart?>()
    val selectStatus = arrayListOf<Boolean>()
    val newSourceStatus = arrayListOf<Boolean>()
    val updateSourceStatus = arrayListOf<Boolean>()

    /** 同站点判断结果，与 [allSources] 等长；没判断过或没有“地址不同的同站点本地版本”时为 null */
    val siteJudgements = arrayListOf<SameSiteJudgement?>()

    // 每条的状态指纹。重新比对时指纹没变就保留用户的手动勾选，变了才回到默认勾选
    private val stateKeys = arrayListOf<List<Any?>>()
    private var siteJudged = false
    private var importStarted = false
    // 同站点判断的结果，由界面取走后清空，界面重建时不会重复提示
    private var pendingSiteJudgeCount: Int? = null

    private val versionGateway = BookSourceVersionRepository(appDb.bookSourceDao)

    val isSelectAll: Boolean
        get() {
            selectStatus.forEach {
                if (!it) {
                    return false
                }
            }
            return true
        }

    val isSelectAllNew: Boolean
        get() {
            newSourceStatus.forEachIndexed { index, b ->
                if (b && !selectStatus[index]) {
                    return false
                }
            }
            return true
        }

    val isSelectAllUpdate: Boolean
        get() {
            updateSourceStatus.forEachIndexed { index, b ->
                if (b && !selectStatus[index]) {
                    return false
                }
            }
            return true
        }

    val selectCount: Int
        get() {
            var count = 0
            selectStatus.forEach {
                if (it) {
                    count++
                }
            }
            return count
        }

    fun importSelect(finally: () -> Unit) {
        execute {
            val group = groupName?.trim()
            val keepName = AppConfig.importKeepName
            val keepGroup = AppConfig.importKeepGroup
            val keepEnable = AppConfig.importKeepEnable
            val selectSource = arrayListOf<BookSource>()
            // 同站点合并：保留的导入版本地址 → 它替代的本地旧版本地址
            val merges = linkedMapOf<String, List<String>>()
            selectStatus.forEachIndexed { index, b ->
                if (b) {
                    val source = allSources[index]
                    checkSources[index]?.let {
                        if (keepName) {
                            source.bookSourceName = it.bookSourceName
                        }
                        if (keepGroup) {
                            source.bookSourceGroup = it.bookSourceGroup
                        }
                        if (keepEnable) {
                            source.enabled = it.enabled
                            source.enabledExplore = it.enabledExplore
                        }
                        source.customOrder = it.customOrder
                    }
                    if (!group.isNullOrEmpty()) {
                        if (isAddGroup) {
                            val groups = linkedSetOf<String>()
                            source.bookSourceGroup?.splitNotBlank(AppPattern.splitGroupRegex)?.let {
                                groups.addAll(it)
                            }
                            groups.add(group)
                            source.bookSourceGroup = groups.joinToString(",")
                        } else {
                            source.bookSourceGroup = group
                        }
                    }
                    selectSource.add(source)
                    mergedAwayUrls(index, source)?.let { merges[source.bookSourceUrl] = it }
                }
            }
            SourceHelp.insertBookSource(*selectSource.toTypedArray())
            // 同站点合并：导入的新版落库后，再把它替代的本地旧版并入
            SourceHelp.mergeBookSources(merges)
            ContentProcessor.upReplaceRules()
        }.onError {
            // 导入或合并中途出错时书源可能只落库了一部分，必须让用户知道，不能只留在调试日志里
            context.toastOnUi(it.localizedMessage)
        }.onFinally {
            finally.invoke()
        }
    }

    fun importSource(text: String) {
        // 界面重建后 onViewCreated 会再走一遍；ViewModel 还在时不能重复导入，否则列表翻倍
        if (importStarted) return
        importStarted = true
        execute {
            val mText = text.trim()
            // 首字符是 [ / { 的交给统一解析器（里面区分 JSON 合集与 sourceUrls 包装）
            val isJsonLike = mText.startsWith("[") || mText.startsWith("{")
            when {
                !isJsonLike && mText.isAbsUrl() -> {
                    importSourceUrl(mText)
                }

                !isJsonLike && mText.isUri() -> {
                    Uri.parse(mText).inputStream(context).getOrThrow().bufferedReader().use {
                        readBookSourceImport(it, false, ::addSource) { }
                    }
                }

                // 粘贴内容：JSON、纯 JS 文本或 sourceUrls 包装都走同一个解析器
                else -> StringReader(mText).use {
                    readBookSourceImport(it, true, ::addSource, ::importSourceUrl)
                }
            }
        }.onError {
            errorLiveData.postValue("ImportError:${it.localizedMessage}")
            AppLog.put("ImportError:${it.localizedMessage}", it, dialogName = "导入书源")
        }.onSuccess {
            comparisonSource()
        }
    }

    private suspend fun importSourceUrl(url: String) {
        RuleUpdate.cacheBookSourceMap[url]?.also {
            allSources.addAll(it)
            RuleUpdate.cacheBookSourceMap.remove(url)
            return
        }
        okHttpClient.newCallResponseBody {
            if (url.endsWith("#requestWithoutUA")) {
                url(url.substringBeforeLast("#requestWithoutUA"))
                header(AppConst.UA_NAME, "null")
            } else {
                url(url)
            }
        }.decompressed().byteStream().use { inputS ->
            // 网址返回的可能是 JSON 合集，也可能是一份 .js 单文件书源
            readBookSourceImport(inputS.reader().buffered(), false, ::addSource) { }
        }
    }

    private fun addSource(source: BookSource) {
        if (source.bookSourceUrl.isEmpty()) {
            throw NoStackTraceException("不是书源")
        }
        allSources.add(source)
    }

    /**
     * 把导入的书源与本地书源比对，刷新勾选与状态。
     *
     * 首次导入后调用；从本地旧版编辑页返回后也调用——期间本地书源可能被改动或删除，
     * 沿用旧比对会让“更新”变“旧版覆盖新版”。比对结果在主线程应用，界面读取的列表不会被 IO 线程同时改写。
     */
    fun comparisonSource() {
        execute {
            queryComparisons()
        }.onSuccess {
            applyComparisons(it)
            successLiveData.value = allSources.size
        }
    }

    /** 「判断合并同站点书源」：按域名或 IP:端口找出本地同一书源的其他版本 */
    fun judgeSameSite() {
        siteJudged = true
        execute {
            queryComparisons()
        }.onSuccess {
            pendingSiteJudgeCount = it.count { it.site?.decision == SameSiteDecision.MERGE }
            applyComparisons(it)
            successLiveData.value = allSources.size
        }
    }

    /** 取走最近一次同站点判断的结果（可合并的条数），只在判断刚完成时有值 */
    fun takeSiteJudgeResult(): Int? = pendingSiteJudgeCount.also { pendingSiteJudgeCount = null }

    /** 第 [index] 条相对本地书源的状态，决定列表上的文字提示 */
    fun importState(index: Int): ImportSourceState {
        val importedTime = allSources.getOrNull(index)?.lastUpdateTime ?: return ImportSourceState.NEW
        val site = siteJudgements.getOrNull(index)
        val exact = checkSources.getOrNull(index)
        if (exact == null) {
            return when (site?.decision) {
                SameSiteDecision.MERGE -> ImportSourceState.MERGE
                SameSiteDecision.KEEP_LOCAL -> ImportSourceState.KEEP_LOCAL
                SameSiteDecision.OLDER_IMPORT -> ImportSourceState.OLDER_IMPORT
                SameSiteDecision.UNDECIDED -> ImportSourceState.UNDECIDED
                null -> ImportSourceState.NEW
            }
        }
        if (site?.decision == SameSiteDecision.MERGE) {
            return ImportSourceState.UPDATE_MERGE
        }
        return when (SourceVersionRule.relation(importedTime, exact.lastUpdateTime)) {
            SourceVersionRelation.NEWER -> ImportSourceState.UPDATE
            SourceVersionRelation.OLDER -> ImportSourceState.LOCAL_NEWER
            else -> ImportSourceState.EXIST
        }
    }

    /** 第 [index] 条相关的本地书源版本（同地址的排最前），供打开旧版编辑页比较 */
    fun localVersions(index: Int): List<SourceVersion> {
        val exact = checkSources.getOrNull(index)?.let { listOf(it.toVersion()) }.orEmpty()
        return exact + siteJudgements.getOrNull(index)?.localVersions.orEmpty()
    }

    /** 已勾选、且导入后会合并本地旧版的条数 */
    fun pendingMergeCount(): Int =
        selectStatus.indices.count { mergedAwayUrls(it, allSources[it])?.isNotEmpty() == true }

    /** 第 [index] 条选中导入时要并入的本地旧版本地址；不是合并项时返回 null */
    private fun mergedAwayUrls(index: Int, source: BookSource): List<String>? {
        val judgement = siteJudgements.getOrNull(index) ?: return null
        if (judgement.decision != SameSiteDecision.MERGE) return null
        return judgement.localVersions.map { it.sourceUrl }.filter { it != source.bookSourceUrl }
    }

    private suspend fun queryComparisons(): List<Comparison> {
        val exactParts = allSources.map { appDb.bookSourceDao.getBookSourcePart(it.bookSourceUrl) }
        val judgements = if (siteJudged) {
            SameSiteMergePlanner.judge(
                imported = allSources.map { it.toVersion() },
                local = versionGateway.listVersions(),
            )
        } else {
            List(allSources.size) { null }
        }
        return exactParts.mapIndexed { index, part -> Comparison(part, judgements[index]) }
    }

    private fun applyComparisons(comparisons: List<Comparison>) {
        val oldKeys = ArrayList(stateKeys)
        val oldSelect = ArrayList(selectStatus)
        checkSources.clear()
        selectStatus.clear()
        newSourceStatus.clear()
        updateSourceStatus.clear()
        siteJudgements.clear()
        stateKeys.clear()
        comparisons.forEachIndexed { index, comparison ->
            val importedTime = allSources[index].lastUpdateTime
            val key = comparison.stateKey()
            checkSources.add(comparison.exact)
            siteJudgements.add(comparison.site)
            // “选中新增源/更新源”只管纯粹的新增和同地址更新；同站点的条目留给用户逐条判断
            newSourceStatus.add(comparison.isNew)
            updateSourceStatus.add(comparison.isExactOlder(importedTime))
            stateKeys.add(key)
            selectStatus.add(
                if (oldKeys.getOrNull(index) == key) {
                    oldSelect.getOrNull(index) ?: comparison.defaultSelect(importedTime)
                } else {
                    comparison.defaultSelect(importedTime)
                }
            )
        }
    }

    /** 一条导入书源与本地书源的比对结果 */
    private class Comparison(
        /** 同地址的本地书源 */
        val exact: BookSourcePart?,
        /** 同站点判断结果，只含地址不同的本地版本 */
        val site: SameSiteJudgement?,
    ) {
        /** 本地既没有同地址书源，也没有地址不同的同站点版本 */
        val isNew: Boolean
            get() = exact == null && site == null

        fun isExactOlder(importedTime: Long): Boolean =
            exact != null && importedTime > exact.lastUpdateTime

        /** 默认勾选：本地没有相关版本，或导入版本更新（含同站点合并）；同站点但拿不准的不默认添加，避免再多一个版本 */
        fun defaultSelect(importedTime: Long): Boolean = when {
            site?.decision == SameSiteDecision.MERGE -> true
            exact != null -> isExactOlder(importedTime)
            site != null -> false
            else -> true
        }

        fun stateKey(): List<Any?> = listOf(exact?.lastUpdateTime, site)
    }

    private fun BookSource.toVersion() = SourceVersion(bookSourceUrl, bookSourceName, lastUpdateTime)

    private fun BookSourcePart.toVersion() = SourceVersion(bookSourceUrl, bookSourceName, lastUpdateTime)
}
