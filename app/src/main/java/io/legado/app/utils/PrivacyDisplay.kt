package io.legado.app.utils

internal fun cookieDisplay(cookie: String, reveal: Boolean): String = when {
    reveal || cookie.isEmpty() -> cookie
    '=' in cookie -> cookie.substringBefore('=') + "=••••"
    else -> "••••"
}

/** Common source for notification text and media session metadata. */
internal data class AudioDetails private constructor(
    val book: String?,
    val chapter: String?,
    val author: String?
) {
    fun title(status: String) = if (book == null) status else "$status: $book"

    companion object {
        fun forDisplay(hidden: Boolean, book: String?, chapter: String?, author: String?) =
            if (hidden) AudioDetails(null, null, null) else AudioDetails(book, chapter, author)
    }
}
