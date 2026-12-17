package io.legado.app.help.book

import io.legado.app.data.entities.Book

/**
 * 书单导入的占位与汇总纯逻辑。
 *
 * 书单（导入书单）按书名+作者在启用书源中精确匹配，匹配不到的书籍以占位书落库：
 * origin 置空 + bookUrl 打占位前缀（[Book.unmatchedTag]），归入按 [GROUP_NAME] 复用的
 * 「无匹配」分组；书源可用后由占位升级替换为实书（[upgradedBook]）。
 * 本文件不含 Android 依赖，配套 JVM 单测见 BookshelfImportTest。
 */
object UnmatchedPlaceholder {

    /**
     * 「无匹配」分组名：多次导入按名查到即复用、查不到才建组（存库数据，不走多语言资源，
     * 否则语言切换后按名复用会建出第二份分组）。
     */
    const val GROUP_NAME = "无匹配"

    /** 占位书 bookUrl：前缀 + 书名::作者（books 表主键唯一） */
    fun bookUrl(name: String, author: String): String = "${Book.unmatchedTag}$name::$author"

    /**
     * 创建占位书：canUpdate 置 false，避免书架更新链路对无源书籍发起无效检查
     */
    fun createBook(name: String, author: String, intro: String?, groupId: Long): Book = Book(
        bookUrl = bookUrl(name, author),
        origin = "",
        name = name,
        author = author,
        intro = intro,
        group = groupId,
        canUpdate = false,
    )

    /**
     * 占位书升级为实书：清除无匹配分组位（用户手动加的其他分组位保留），
     * 恢复自动更新。占位书的阅读/分组配置尚未产生，直接沿用实书自身数据即可。
     */
    fun upgradedBook(matched: Book, placeholder: Book, unmatchedGroupId: Long): Book {
        matched.group = placeholder.group and unmatchedGroupId.inv()
        matched.canUpdate = true
        return matched
    }

    /** 书源库签名：数量与最新更新时间合成，用于跳过无变化的书源库重扫 */
    fun sourceSignature(count: Int, maxLastUpdateTime: Long): Long =
        count.toLong() * 31L + maxLastUpdateTime
}

/** 书单 JSON 中的一条书籍信息（导出格式只含 name/author/intro） */
data class BookshelfImportEntry(val name: String, val author: String, val intro: String?)

/**
 * 按书名+作者去重，保留首个出现的条目。
 * @return 去重后的条目与重复条目数（重复条目按"已在书架"计入汇总）
 */
fun List<BookshelfImportEntry>.distinctEntries(): Pair<List<BookshelfImportEntry>, Int> {
    val seen = HashSet<Pair<String, String>>()
    var duplicates = 0
    val unique = ArrayList<BookshelfImportEntry>()
    forEach { entry ->
        val key = entry.name to entry.author
        if (seen.add(key)) {
            unique.add(entry)
        } else {
            duplicates++
        }
    }
    return unique to duplicates
}

/** 书单导入的单本书处理结果 */
sealed class ImportOutcome {
    /** 新导入成功（匹配到书源并落库） */
    object Imported : ImportOutcome()

    /** 无匹配书源，需新建占位 */
    data class PlaceholderNew(val entry: BookshelfImportEntry) : ImportOutcome()

    /** 已有占位仍未匹配，保持原样 */
    object PlaceholderKept : ImportOutcome()

    /** 已有占位本次匹配成功，待原位升级替换 */
    data class PlaceholderUpgraded(val matched: Book, val placeholder: Book) : ImportOutcome()

    /** 已在书架（或文件内重复） */
    object Exists : ImportOutcome()

    /** 条目无效（书名为空） */
    object Invalid : ImportOutcome()
}

/**
 * 书单导入汇总。
 * [unmatchedGroupId] 供 UI 跳转「无匹配」分组；无占位相关变化时为 null。
 */
data class ImportSummary(
    val imported: Int,
    val placeholderNew: Int,
    val placeholderKept: Int,
    val exists: Int,
    val invalid: Int,
    val unmatchedGroupId: Long?,
) {
    /** 本次无匹配书源、已占位保留的总数（新建占位 + 既有占位保持） */
    val unmatchedTotal: Int get() = placeholderNew + placeholderKept

    /** 处理的条目总数 */
    val total: Int get() = imported + unmatchedTotal + exists + invalid
}

/** 逐本结果折算为汇总 */
fun Iterable<ImportOutcome>.toImportSummary(unmatchedGroupId: Long?): ImportSummary {
    var imported = 0
    var placeholderNew = 0
    var placeholderKept = 0
    var exists = 0
    var invalid = 0
    forEach { outcome ->
        when (outcome) {
            is ImportOutcome.Imported -> imported++
            is ImportOutcome.PlaceholderNew -> placeholderNew++
            is ImportOutcome.PlaceholderKept -> placeholderKept++
            is ImportOutcome.PlaceholderUpgraded -> imported++
            is ImportOutcome.Exists -> exists++
            is ImportOutcome.Invalid -> invalid++
        }
    }
    return ImportSummary(imported, placeholderNew, placeholderKept, exists, invalid, unmatchedGroupId)
}
