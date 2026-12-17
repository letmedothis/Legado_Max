package io.legado.app.help.book

import io.legado.app.constant.BookType
import io.legado.app.data.entities.Book
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书单导入占位逻辑的单元测试：占位书工厂与判定、占位升级映射、条目去重、汇总折叠、书源库签名。
 */
class BookshelfImportTest {

    @Test
    fun `占位书工厂保留书名作者简介并打上占位标记`() {
        val book = UnmatchedPlaceholder.createBook("书名", "作者", "简介", 8L)

        assertEquals("书名", book.name)
        assertEquals("作者", book.author)
        assertEquals("简介", book.intro)
        assertEquals(8L, book.group)
        assertEquals("", book.origin)
        assertFalse(book.canUpdate)
        assertEquals("${Book.unmatchedTag}书名::作者", book.bookUrl)
        assertTrue(book.isUnmatchedPlaceholder)
    }

    @Test
    fun `占位判定只认空来源加占位前缀`() {
        val placeholder = UnmatchedPlaceholder.createBook("书名", "作者", null, 0L)
        assertTrue(placeholder.isUnmatchedPlaceholder)

        // 本地书：origin 是本地标记
        val local = Book(bookUrl = "/sdcard/a.txt", origin = BookType.localTag, name = "a")
        assertFalse(local.isUnmatchedPlaceholder)

        // 网络书：origin 是书源地址
        val net = Book(bookUrl = "https://a.com/1", origin = "https://a.com", name = "a")
        assertFalse(net.isUnmatchedPlaceholder)

        // 默认构造：origin 是本地标记，bookUrl 为空
        assertFalse(Book().isUnmatchedPlaceholder)

        // 前缀匹配但 origin 不为空的不算占位
        val prefixedWithOrigin = Book(
            bookUrl = "${Book.unmatchedTag}x::y",
            origin = "https://a.com",
        )
        assertFalse(prefixedWithOrigin.isUnmatchedPlaceholder)
    }

    @Test
    fun `占位升级清除无匹配位并保留其他分组位`() {
        val unmatchedGroupId = 1L shl 10
        val otherGroupId = 1L shl 12
        val placeholder = UnmatchedPlaceholder.createBook("书名", "作者", null, unmatchedGroupId or otherGroupId)
        val matched = Book(bookUrl = "https://a.com/1", origin = "https://a.com", name = "书名")

        val upgraded = UnmatchedPlaceholder.upgradedBook(matched, placeholder, unmatchedGroupId)

        assertEquals(otherGroupId, upgraded.group)
        assertTrue(upgraded.canUpdate)
        assert(upgraded === matched)
    }

    @Test
    fun `只挂无匹配位的占位升级后回到未分组`() {
        val unmatchedGroupId = 1L shl 10
        val placeholder = UnmatchedPlaceholder.createBook("书名", "作者", null, unmatchedGroupId)
        val matched = Book(bookUrl = "https://a.com/1", origin = "https://a.com", name = "书名")

        val upgraded = UnmatchedPlaceholder.upgradedBook(matched, placeholder, unmatchedGroupId)

        assertEquals(0L, upgraded.group)
    }

    @Test
    fun `书单条目按书名作者去重保留首个并统计重复数`() {
        val entries = listOf(
            BookshelfImportEntry("书名", "作者", "简介1"),
            BookshelfImportEntry("书名", "作者", "简介2"),
            BookshelfImportEntry("书名", "另一作者", null),
            BookshelfImportEntry("", "", null),
            BookshelfImportEntry("", "", null),
        )

        val (unique, duplicates) = entries.distinctEntries()

        assertEquals(3, unique.size)
        assertEquals("简介1", unique[0].intro)
        assertEquals(2, duplicates)
    }

    @Test
    fun `导入汇总按类别正确折叠`() {
        val outcomes = listOf(
            ImportOutcome.Imported,
            ImportOutcome.PlaceholderUpgraded(
                Book(name = "a"), UnmatchedPlaceholder.createBook("a", "", null, 0L),
            ),
            ImportOutcome.PlaceholderNew(BookshelfImportEntry("b", "", null)),
            ImportOutcome.PlaceholderKept,
            ImportOutcome.Exists,
            ImportOutcome.Invalid,
        )

        val summary = outcomes.toImportSummary(unmatchedGroupId = 1L shl 10)

        assertEquals(2, summary.imported)
        assertEquals(1, summary.placeholderNew)
        assertEquals(1, summary.placeholderKept)
        assertEquals(1, summary.exists)
        assertEquals(1, summary.invalid)
        assertEquals(1L shl 10, summary.unmatchedGroupId)
        assertEquals(2, summary.unmatchedTotal)
        assertEquals(6, summary.total)
    }

    @Test
    fun `书源库签名随数量或更新时间变化`() {
        val base = UnmatchedPlaceholder.sourceSignature(count = 10, maxLastUpdateTime = 100L)

        assertEquals(base, UnmatchedPlaceholder.sourceSignature(10, 100L))
        assertTrue(base != UnmatchedPlaceholder.sourceSignature(11, 100L))
        assertTrue(base != UnmatchedPlaceholder.sourceSignature(10, 200L))
    }
}
