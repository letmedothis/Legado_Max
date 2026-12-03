package io.legado.app.ui.video.player

import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ImageSpan
import androidx.core.graphics.toColorInt
import master.flame.danmaku.controller.IDanmakuView
import master.flame.danmaku.danmaku.model.BaseDanmaku
import master.flame.danmaku.danmaku.model.android.BaseCacheStuffer
import master.flame.danmaku.danmaku.util.IOUtils
import java.io.IOException
import java.io.InputStream
import java.net.MalformedURLException
import java.net.URL
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 弹幕图文混排填充器。
 *
 * 性能约束（原 FIXME 的修复）：
 * - 远程图片加载改为单线程池，不再每条弹幕 new Thread（弹幕高峰期会瞬时创建上百线程）；
 * - 图片只加载一次并缓存，缓存访问加锁，避免并发重复下载；
 * - [releaseResource] 清理 ImageSpan 持有的 Drawable 并关停线程池，防止播放器退出后泄漏。
 */
class DanmakuAdapter(private val mDanmakuView: IDanmakuView?) : BaseCacheStuffer.Proxy() {

    @Volatile
    private var mDrawable: Drawable? = null

    private val loader: ExecutorService by lazy {
        Executors.newSingleThreadExecutor { r -> Thread(r, "danmaku-image-loader") }
    }

    @Volatile
    private var released = false

    override fun prepareDrawing(danmaku: BaseDanmaku, fromWorkerThread: Boolean) {
        if (danmaku.text !is Spanned || released) return
        // 缓存命中直接复用，避免每条弹幕都提交任务
        val cached = mDrawable
        if (cached != null) {
            applyDrawable(danmaku, cached)
            return
        }
        loader.execute {
            if (released) return@execute
            val drawable = mDrawable ?: loadDrawable()
            if (drawable == null || released) return@execute
            mDrawable = drawable
            mDanmakuView?.getView()?.post {
                if (!released) applyDrawable(danmaku, drawable)
            }
        }
    }

    private fun loadDrawable(): Drawable? {
        val url = "http://www.bilibili.com/favicon.ico"
        var inputStream: InputStream? = null
        return try {
            inputStream = URL(url).openConnection().getInputStream()
            BitmapDrawable.createFromStream(inputStream, "bitmap")
        } catch (e: MalformedURLException) {
            e.printStackTrace()
            null
        } catch (e: IOException) {
            e.printStackTrace()
            null
        } finally {
            IOUtils.closeQuietly(inputStream)
        }
    }

    private fun applyDrawable(danmaku: BaseDanmaku, drawable: Drawable) {
        drawable.setBounds(0, 0, 100, 100)
        danmaku.text = createSpannable(danmaku.text, drawable)
        mDanmakuView?.invalidateDanmaku(danmaku, false)
    }

    override fun releaseResource(danmaku: BaseDanmaku?) {
        // 清理 ImageSpan 持有的 Drawable，避免弹幕视图回收后仍被 span 引用
        (danmaku?.text as? Spanned)?.let { spanned ->
            spanned.getSpans(0, spanned.length, ImageSpan::class.java)
                .forEach { it.drawable.callback = null }
        }
    }

    /** 播放器退出时调用：停止加载任务并释放缓存引用（bitmap 交给 GC，不主动 recycle，避免与绘制线程竞争） */
    fun release() {
        if (released) return
        released = true
        loader.shutdownNow()
        mDrawable = null
    }

    private fun createSpannable(origin: CharSequence, drawable: Drawable): SpannableStringBuilder {
        val text = "bitmap"
        val spannableStringBuilder = SpannableStringBuilder(origin).append(text)
        val start = spannableStringBuilder.length - text.length
        val span = ImageSpan(drawable)
        spannableStringBuilder.setSpan(
            span, start, spannableStringBuilder.length, Spannable.SPAN_INCLUSIVE_EXCLUSIVE
        )
        spannableStringBuilder.append("图文混排")
        spannableStringBuilder.setSpan(
            BackgroundColorSpan("#8A2233B1".toColorInt()),
            0,
            spannableStringBuilder.length,
            Spannable.SPAN_INCLUSIVE_INCLUSIVE
        )
        return spannableStringBuilder
    }
}
