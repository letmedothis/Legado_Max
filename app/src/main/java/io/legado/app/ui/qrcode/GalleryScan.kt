package io.legado.app.ui.qrcode

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal sealed interface GalleryScan {
    data class Success(val text: String) : GalleryScan
    data object InvalidImage : GalleryScan
    data object ReadFailed : GalleryScan
    data object NoCode : GalleryScan
}

/** Limit both the decoded bitmap and ZXing's additional pixel buffers on large photos. */
internal suspend fun scanSamples(
    width: Int,
    height: Int,
    decode: (Int) -> GalleryScan?
): GalleryScan {
    if (width <= 0 || height <= 0) return GalleryScan.InvalidImage
    val edge = maxOf(width, height)
    var sample = 1
    while (edge > 1024L * sample) sample *= 2
    while (true) {
        currentCoroutineContext().ensureActive()
        val result = decode(sample) ?: return GalleryScan.InvalidImage
        if (result != GalleryScan.NoCode || sample == 1) return result
        sample /= 2
        if (edge > 2048L * sample) return GalleryScan.NoCode
    }
}
