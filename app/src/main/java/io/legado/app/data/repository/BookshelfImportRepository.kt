package io.legado.app.data.repository

import io.legado.app.data.dao.BookDao
import io.legado.app.data.dao.BookGroupDao
import io.legado.app.data.dao.BookSourceDao
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.domain.gateway.BookshelfImportGateway
import io.legado.app.help.book.UnmatchedPlaceholder

/**
 * 书单导入 / 占位书补全的数据实现。
 * DAO 由调用方构造注入（本项目 DI 现状见 repository-rules.md §2，Hilt 铺开后统一改 @Inject）。
 */
class BookshelfImportRepository(
    private val bookDao: BookDao,
    private val bookGroupDao: BookGroupDao,
    private val bookSourceDao: BookSourceDao,
) : BookshelfImportGateway {

    override suspend fun enabledSourceParts(): List<BookSourcePart> =
        bookSourceDao.allEnabledPart

    override suspend fun findBook(name: String, author: String): Book? =
        bookDao.getBook(name, author)

    override suspend fun insertBook(book: Book) = bookDao.insert(book)

    override suspend fun getUnmatchedGroupId(): Long? =
        bookGroupDao.getByName(UnmatchedPlaceholder.GROUP_NAME)?.groupId

    override suspend fun ensureUnmatchedGroup(): Long {
        getUnmatchedGroupId()?.let { return it }
        // 写法与 GroupViewModel.addGroup 一致：取空闲分组位，
        // 组行缺失但位可能被旧书籍残留时，先清位再落组
        val groupId = bookGroupDao.getUnusedId()
        // 分组位耗尽时 getUnusedId 会回绕出 0，挂在 0 位上的占位书任何分组视图都看不到，
        // 直接报错让导入以「书单导入失败」提示收场
        check(groupId > 0L) { "书架分组已达上限，无法创建无匹配分组" }
        if (bookGroupDao.getByID(groupId) == null) {
            bookDao.removeGroup(groupId)
        }
        bookGroupDao.insert(
            BookGroup(
                groupId = groupId,
                groupName = UnmatchedPlaceholder.GROUP_NAME,
                order = bookGroupDao.maxOrder + 1,
            )
        )
        return groupId
    }

    override suspend fun replacePlaceholder(placeholder: Book, newBook: Book) =
        bookDao.replace(placeholder, newBook)

    override suspend fun unmatchedPlaceholders(): List<Book> =
        bookDao.unmatchedPlaceholderBooks()

    override suspend fun sourceLibrarySignature(): Long =
        UnmatchedPlaceholder.sourceSignature(
            bookSourceDao.allCount(),
            bookSourceDao.maxLastUpdateTime() ?: 0L,
        )
}
