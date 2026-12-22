package io.legado.app.help

import android.content.Context
import android.os.Build
import android.os.Debug
import android.os.Looper
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppLog
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.LocalConfig
import io.legado.app.model.ReadAloud
import io.legado.app.utils.SafeDiagnostics
import io.legado.app.utils.createFolderReplace
import io.legado.app.utils.externalCache
import io.legado.app.utils.getFile
import io.legado.app.utils.longToastOnUiLegacy
import io.legado.app.utils.sendToClip
import java.io.File
import splitties.init.appCtx

/**
 * 异常管理类
 */
class CrashHandler(val context: Context) : Thread.UncaughtExceptionHandler {

    /**
     * 系统默认UncaughtExceptionHandler
     */
    private var mDefaultHandler = Thread.getDefaultUncaughtExceptionHandler()

    init {
        //设置该CrashHandler为系统默认的
        Thread.setDefaultUncaughtExceptionHandler(this)
    }

    /**
     * uncaughtException 回调函数
     */
    override fun uncaughtException(thread: Thread, ex: Throwable) {
        if (shouldAbsorb(ex)) {
            AppLog.put("发生未捕获的异常 ${ex.javaClass.name}")
            Looper.loop()
        } else {
            ReadAloud.stop(context)
            handleException(ex)
            mDefaultHandler?.uncaughtException(thread, ex)
        }
    }

    private fun shouldAbsorb(e: Throwable): Boolean {
        return when {
            e::class.simpleName == "CannotDeliverBroadcastException" -> true
            e is SecurityException && e.message?.contains(
                "nor current process has android.permission.OBSERVE_GRANT_REVOKE_PERMISSIONS",
                true
            ) == true -> true

            else -> false
        }
    }

    /**
     * 处理该异常
     */
    private fun handleException(ex: Throwable?) {
        if (ex == null) return
        LocalConfig.appCrash = true
        saveCrashInfo2File(ex)
        if (AppConfig.copyCrashLog) {
            runCatching { context.sendToClip(ex.javaClass.name) }
                .onFailure { AppLog.put("复制崩溃摘要失败 ${it.javaClass.name}") }
        }
        if ((ex is OutOfMemoryError || ex.cause is OutOfMemoryError) && AppConfig.recordHeapDump) {
            doHeapDump()
        }
        context.longToastOnUiLegacy(ex.javaClass.name)
        Thread.sleep(3000)
    }

    companion object {
        /** 启动、生成及查看日志时清理应用缓存，不改动用户备份目录中的旧文件。 */
        @Synchronized
        fun pruneLogs() {
            val now = System.currentTimeMillis()
            listOfNotNull(appCtx.cacheDir, appCtx.externalCacheDir).forEach { root ->
                runCatching { SafeDiagnostics.prune(File(root, "crash"), now) }
                    .onFailure { AppLog.put("清理崩溃日志失败 ${it.javaClass.name}") }
            }
        }

        /** 崩溃处理完成前同步保存，写入失败仍须交给系统处理原异常。 */
        @Synchronized
        fun saveCrashInfo2File(ex: Throwable) {
            runCatching {
                val dir = File(appCtx.cacheDir, "crash")
                check(dir.isDirectory || dir.mkdirs())
                val report = SafeDiagnostics.report(ex, Build.VERSION.SDK_INT, AppConst.appInfo.versionCode)
                val file = File(dir, "crash-${System.currentTimeMillis()}.log")
                val tmp = File(dir, "${file.name}.tmp")
                try {
                    tmp.writeText(report)
                    check(tmp.renameTo(file))
                } finally {
                    if (tmp.exists()) tmp.delete()
                }
                pruneLogs()
            }.onFailure { android.util.Log.e("AppTag.CrashHandler", "保存崩溃日志失败 ${it.javaClass.name}") }
        }

        /**
         * 进行堆转储
         */
        fun doHeapDump(manually: Boolean = false) {
            val heapDir = appCtx
                .externalCache
                .getFile("heapDump")
            heapDir.createFolderReplace()
            val fileName = if (manually) {
                "heap-dump-manually-${System.currentTimeMillis()}.hprof"
            } else {
                "heap-dump-${System.currentTimeMillis()}.hprof"
            }
            val heapFile = heapDir.getFile(fileName)
            val heapDumpName = heapFile.absolutePath
            Debug.dumpHprofData(heapDumpName)
        }

    }

}
