package io.legado.app.ui.qrcode

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.lifecycle.lifecycleScope
import com.google.zxing.Result
import io.legado.app.R
import io.legado.app.base.BaseActivity
import io.legado.app.databinding.ActivityQrcodeCaptureBinding
import io.legado.app.lib.dialogs.alert
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.QRCodeUtils
import io.legado.app.utils.inputStream
import io.legado.app.utils.viewbindingdelegate.viewBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class QrCodeActivity : BaseActivity<ActivityQrcodeCaptureBinding>(), ScanResultCallback {

    override val binding by viewBinding(ActivityQrcodeCaptureBinding::inflate)

    private var galleryJob: Job? = null
    internal var galleryActive = false
        private set

    private val selectQrImage = registerForActivityResult(HandleFileContract()) { selection ->
        val uri = selection.uri
        galleryActive = uri != null
        if (uri != null) {
            galleryJob = lifecycleScope.launch {
                val scan = withContext(Dispatchers.IO) { scanImage(uri) }
                if (isFinishing) return@launch
                when (scan) {
                    is GalleryScan.Success -> finishWithResult(scan.text)
                    GalleryScan.InvalidImage -> showFailure(R.string.scan_image_invalid)
                    GalleryScan.ReadFailed -> showFailure(R.string.scan_image_read_failed)
                    GalleryScan.NoCode -> showFailure(R.string.scan_image_no_code)
                }
            }
        }
    }

    private suspend fun scanImage(uri: Uri): GalleryScan {
        try {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            uri.inputStream(this).getOrThrow().use { BitmapFactory.decodeStream(it, null, options) }
            options.inJustDecodeBounds = false
            return scanSamples(options.outWidth, options.outHeight) { sample ->
                options.inSampleSize = sample
                val bitmap = uri.inputStream(this).getOrThrow().use {
                    BitmapFactory.decodeStream(it, null, options)
                } ?: return@scanSamples null
                try {
                    val text = QRCodeUtils.parseCodeResult(bitmap, bitmap.width, bitmap.height)?.text
                    if (text.isNullOrBlank()) GalleryScan.NoCode else GalleryScan.Success(text)
                } finally {
                    bitmap.recycle()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return GalleryScan.ReadFailed
        }
    }

    private fun showFailure(message: Int) {
        alert(R.string.gallery, message) {
            positiveButton(R.string.scan_image_reselect) { chooseImage() }
            negativeButton(R.string.scan_image_continue) { galleryActive = false }
            onCancelled { galleryActive = false }
        }
    }

    private fun chooseImage() {
        galleryActive = true
        selectQrImage.launch { mode = HandleFileContract.IMAGE }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.fl_content, QrCodeFragment(), "qrCodeFragment")
                .commit()
        }
    }

    override fun onCompatCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.qr_code_scan, menu)
        return super.onCompatCreateOptionsMenu(menu)
    }

    override fun onCompatOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_choose_from_gallery) {
            if (!galleryActive) chooseImage()
            return true
        }
        return super.onCompatOptionsItemSelected(item)
    }

    override fun onScanResultCallback(result: Result?) {
        result?.text?.takeIf { it.isNotBlank() }?.let(::finishWithResult)
    }

    private fun finishWithResult(text: String) {
        if (isFinishing) return
        setResult(RESULT_OK, Intent().putExtra("result", text))
        finish()
    }

    override fun onDestroy() {
        galleryJob?.cancel()
        super.onDestroy()
    }
}
