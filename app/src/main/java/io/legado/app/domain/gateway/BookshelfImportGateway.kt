package io.legado.app.domain.gateway

import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookSourcePart

/**
 * 书单导入 / 占位书补全的数据契约。
 *
 * 该域紧邻 WebBook 匹配链路（匹配结果直接是 Book 实体），因此沿用实体而非 domain/model 映射；
 * 纯 UI 域（如书架列表展示）才需要 domain/model 转换。
 */
interface BookshelfImportGateway {

    /** 全部启用书源（导入匹配与占位补全共用） */
    suspend fun enabledSourceParts(): List<BookSourcePart>

    /** 按书名批量查询，按书名和作者精确区分已有书籍与占位书。 */
    suspend fun findBooks(names: List<String>): Map<Pair<String, String>, Book>

    suspend fun savePlaceholders(books: List<Book>)

    suspend fun insertBook(book: Book)

    /** 按名查「无匹配」分组 id；不存在时返回 null */
    suspend fun getUnmatchedGroupId(): Long?

    /** 按名取「无匹配」分组 id，不存在则自动建组 */
    suspend fun ensureUnmatchedGroup(): Long

    /** 原位替换占位书为实书（事务：删占位 + 插实书） */
    suspend fun replacePlaceholder(placeholder: Book, newBook: Book)

    /** 全部占位书 */
    suspend fun unmatchedPlaceholders(): List<Book>

    /** 书源库签名（数量+最新更新时间），用于跳过无变化的重扫 */
    suspend fun sourceLibrarySignature(): Long
}
