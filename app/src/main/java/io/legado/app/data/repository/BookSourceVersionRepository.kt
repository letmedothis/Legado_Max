package io.legado.app.data.repository

import io.legado.app.data.dao.BookSourceDao
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.domain.gateway.BookSourceVersionGateway
import io.legado.app.domain.model.SourceVersion

class BookSourceVersionRepository(
    private val bookSourceDao: BookSourceDao,
) : BookSourceVersionGateway {

    override suspend fun listVersions(): List<SourceVersion> =
        bookSourceDao.allPart.map { it.toVersion() }

    private fun BookSourcePart.toVersion() = SourceVersion(
        sourceUrl = bookSourceUrl,
        sourceName = bookSourceName,
        lastUpdateTime = lastUpdateTime,
    )
}
