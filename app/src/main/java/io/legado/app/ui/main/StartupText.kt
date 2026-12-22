package io.legado.app.ui.main

import java.io.InputStream
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext

/** Opening the asset is also disk work, so defer even the stream creation to IO. */
internal suspend fun readStartupText(open: () -> InputStream): String = withContext(IO) {
    open().bufferedReader().use { it.readText() }
}
