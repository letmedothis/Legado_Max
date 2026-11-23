package io.legado.app.help.config

import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonArray
import splitties.init.appCtx

/**
 * Bundled reading styles and the font references that can travel with their configurations.
 */
object ReadThemePresets {
    private const val fontPrefix = "asset:"
    private val fontNames = setOf(
        "NotoSerifSC-Regular.otf",
        "NotoSansSC-Regular.otf",
        "NotoSansSC-Medium.otf",
        "LXGWWenKai-Regular.ttf",
    )

    val configs: List<ReadBookConfig.Config> by lazy {
        val json = appCtx.assets.open("defaultData/readThemePresets.json")
            .bufferedReader().use { it.readText() }
        GSON.fromJsonArray<ReadBookConfig.Config>(json).getOrThrow()
    }

    /** Resolves a known bundled font reference. File paths and content URIs return null. */
    fun fontAssetPath(reference: String): String? {
        if (!reference.startsWith(fontPrefix)) return null
        val name = reference.removePrefix(fontPrefix)
        return if (name in fontNames) "font/readTheme/$name" else null
    }
}
