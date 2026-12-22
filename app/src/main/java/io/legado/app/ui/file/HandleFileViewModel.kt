package io.legado.app.ui.file

import android.app.Application
import android.net.Uri
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.MutableLiveData
import io.legado.app.R
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.AppLog
import io.legado.app.data.entities.UploadHistory
import io.legado.app.help.DirectLinkUpload
import io.legado.app.model.upload.DirectLinkUploadRepository
import io.legado.app.utils.GSON
import io.legado.app.utils.isContentScheme
import io.legado.app.utils.toSafeFileName
import io.legado.app.utils.writeExport
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.TimeoutCancellationException

class HandleFileViewModel(application: Application) : BaseViewModel(application) {

    private val repository = DirectLinkUploadRepository()

    // IntentData 只能读取一次，保留在当前页面的 ViewModel 直到成功或取消。
    internal var exportData: Triple<String, Any, String>? = null
    internal val result = MutableLiveData<Uri>()
    internal val failure = MutableLiveData<Int?>()
    internal var running = false
        private set
    private var target: Uri? = null

    internal fun retry() = export(target)

    internal fun export(directory: Uri?) {
        val (fileName, file, contentType) = exportData ?: return
        if (running || result.value != null) return
        running = true
        target = directory
        failure.value = null
        executeLazy {
            val name = fileName.toSafeFileName()
            require(name.isNotBlank() && name != "." && name != "..")
            if (directory != null) {
                val job = coroutineContext
                val writer: (java.io.OutputStream) -> Unit = { output ->
                    when (file) {
                        is File -> file.inputStream().use { it.copyTo(output) }
                        is ByteArray -> output.write(file)
                        is String -> output.write(file.toByteArray())
                        else -> output.write(GSON.toJson(file).toByteArray())
                    }
                    job.ensureActive()
                }
                return@executeLazy if (directory.isContentScheme()) {
                    val dir = checkNotNull(DocumentFile.fromTreeUri(context, directory))
                    writeExport(context, dir, name, writer).uri
                } else {
                    val dir = File(directory.path ?: directory.toString())
                    Uri.fromFile(writeExport(File(dir, name), writer))
                }
            }
            repository.importDefaultRules()
            val rule = repository.getDefaultRule()
                ?: throw IllegalStateException("没有可用的上传规则")
            
            val startTime = System.currentTimeMillis()
            
            try {
                // 使用新方法获取下载链接和文件大小
                val (downloadUrl, fileSize) = DirectLinkUpload.upLoadWithSize(
                    fileName = name,
                    file = file,
                    contentType = contentType,
                    rule = DirectLinkUpload.Rule(
                        uploadUrl = rule.uploadUrl,
                        downloadUrlRule = rule.downloadUrlRule,
                        summary = rule.summary,
                        compress = rule.compress
                    )
                )
                
                val duration = System.currentTimeMillis() - startTime
                
                val history = UploadHistory(
                    fileName = fileName,
                    fileSize = fileSize,  // 使用从上传方法返回的文件大小
                    contentType = contentType,
                    duration = duration,
                    downloadUrl = downloadUrl,
                    ruleId = rule.id,
                    ruleSummary = rule.summary,
                    success = true
                )
                
                completeUpload(downloadUrl, { AppLog.put("记录上传历史失败 $it") }) {
                    repository.addHistory(history)
                    repository.incrementUploadCount(rule.id)
                }.toUri()
            } catch (e: TimeoutCancellationException) {
                // 外层任务取消仍须向上抛出，上传自身超时则允许用户重新选择操作。
                coroutineContext.ensureActive()
                throw java.io.IOException("Upload timed out")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val duration = System.currentTimeMillis() - startTime
                
                // 失败时也要计算文件大小
                val fileSize = getFileSize(file)
                
                val history = UploadHistory(
                    fileName = fileName,
                    fileSize = fileSize,
                    contentType = contentType,
                    duration = duration,
                    downloadUrl = "",
                    ruleId = rule.id,
                    ruleSummary = rule.summary,
                    success = false,
                    errorMsg = e.javaClass.simpleName
                )
                
                repository.addHistory(history)
                
                throw e
            }
        }.onSuccess {
            running = false
            result.value = it
        }.onError {
            running = false
            failure.value = when {
                it is SecurityException -> R.string.ux_permission
                directory == null -> R.string.ux_upload_failed
                else -> R.string.ux_export_failed
            }
        }.start()
    }

    /**
     * 获取文件大小
     * 支持多种文件类型：File、ByteArray、String、其他对象（转为JSON）
     * 
     * @param file 文件对象
     * @return 文件大小（字节）
     */
    private fun getFileSize(file: Any): Long {
        return when (file) {
            is File -> {
                val size = file.length()
                android.util.Log.d("HandleFileViewModel", "File type: File, size: $size")
                size
            }
            is ByteArray -> {
                val size = file.size.toLong()
                android.util.Log.d("HandleFileViewModel", "File type: ByteArray, size: $size")
                size
            }
            is String -> {
                val size = file.toByteArray().size.toLong()
                android.util.Log.d("HandleFileViewModel", "File type: String, size: $size")
                size
            }
            else -> {
                // 其他类型转换为JSON后计算大小
                try {
                    val json = GSON.toJson(file)
                    val size = json.toByteArray().size.toLong()
                    android.util.Log.d("HandleFileViewModel", "File type: ${file::class.simpleName}, JSON size: $size")
                    size
                } catch (e: Exception) {
                    android.util.Log.e("HandleFileViewModel", "Failed to calculate size for type: ${file::class.simpleName}", e)
                    0L
                }
            }
        }
    }
}

/** 服务器已返回有效链接，历史记录异常不应触发重复上传。 */
internal suspend fun completeUpload(
    url: String,
    warn: (String) -> Unit,
    saveHistory: suspend () -> Unit,
): String {
    try {
        saveHistory()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        warn(e.javaClass.simpleName)
    }
    return url
}
