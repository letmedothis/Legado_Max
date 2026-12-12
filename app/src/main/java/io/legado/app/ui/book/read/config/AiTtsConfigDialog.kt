package io.legado.app.ui.book.read.config

import android.media.MediaPlayer
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.databinding.DialogAiTtsConfigBinding
import io.legado.app.lib.dialogs.selector
import io.legado.app.lib.theme.primaryColor
import io.legado.app.model.ReadAloud
import io.legado.app.model.aiTts.AiTtsConfig
import io.legado.app.model.aiTts.AiTtsEngine
import io.legado.app.model.aiTts.AiTtsException
import io.legado.app.utils.setLayout
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding
import splitties.init.appCtx
import splitties.views.onClick
import java.io.File

/**
 * AI 朗读引擎配置：接口密钥 + 音色，支持试听。
 */
class AiTtsConfigDialog() : BaseDialogFragment(R.layout.dialog_ai_tts_config, true) {

    constructor(engineId: String) : this() {
        arguments = Bundle().apply {
            putString("engineId", engineId)
        }
    }

    private val binding by viewBinding(DialogAiTtsConfigBinding::bind)
    private var engine: AiTtsEngine = AiTtsEngine.DeepSeek
    private var voice: String = ""
    private var mediaPlayer: MediaPlayer? = null
    private var previewFile: File? = null

    override fun onStart() {
        super.onStart()
        setLayout(0.9f, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        engine = AiTtsEngine.byId(arguments?.getString("engineId")) ?: AiTtsEngine.DeepSeek
        voice = AiTtsConfig.voice(engine)
        binding.toolBar.setBackgroundColor(primaryColor)
        binding.toolBar.title = engine.title
        binding.tieApiKey.setText(AiTtsConfig.apiKey(engine))
        binding.tvHint.text = getString(R.string.ai_tts_hint, engine.endpoint)
        upVoiceView()
        binding.tvVoice.onClick { showVoiceSelector() }
        binding.btnPreview.onClick { preview() }
        binding.btnCancel.onClick { dismiss() }
        binding.btnOk.onClick { save() }
    }

    override fun onDestroy() {
        super.onDestroy()
        releaseMediaPlayer()
        previewFile?.delete()
        previewFile = null
    }

    private fun upVoiceView() {
        binding.tvVoice.text = engine.voiceLabel(voice)
    }

    private fun showVoiceSelector() {
        val labels = engine.voices.map { it.label as CharSequence }
        context?.selector(labels) { _, index ->
            engine.voices.getOrNull(index)?.let {
                voice = it.id
                upVoiceView()
            }
        }
    }

    private fun preview() {
        val apiKey = binding.tieApiKey.text?.toString()?.trim().orEmpty()
        if (apiKey.isBlank()) {
            toastOnUi(getString(R.string.ai_tts_api_key_required, engine.title))
            return
        }
        val provider = AiTtsConfig.providerOf(engine, key = apiKey, voiceId = voice)
        val previewText = getString(R.string.ai_tts_preview_text)
        binding.btnPreview.isEnabled = false
        toastOnUi(R.string.ai_tts_preview_loading)
        execute {
            val bytes = provider.synthesize(previewText)
            val file = File(appCtx.cacheDir, "aiTtsPreview.wav")
            file.writeBytes(bytes)
            file
        }.onSuccess { file ->
            playPreview(file)
        }.onError { e ->
            val message = (e as? AiTtsException)?.userMessage
                ?: e.localizedMessage
                ?: e.javaClass.simpleName
            toastOnUi(getString(R.string.ai_tts_preview_failed, message))
        }.onFinally {
            if (view != null) {
                binding.btnPreview.isEnabled = true
            }
        }
    }

    private fun playPreview(file: File) {
        releaseMediaPlayer()
        previewFile = file
        val player = MediaPlayer()
        mediaPlayer = player
        runCatching {
            player.setDataSource(file.absolutePath)
            player.setOnPreparedListener {
                it.start()
                toastOnUi(R.string.ai_tts_preview_success)
            }
            player.setOnCompletionListener {
                releaseMediaPlayer()
            }
            player.setOnErrorListener { _, _, _ ->
                toastOnUi(getString(R.string.ai_tts_preview_failed, "音频无法播放"))
                releaseMediaPlayer()
                true
            }
            player.prepareAsync()
        }.onFailure {
            toastOnUi(getString(R.string.ai_tts_preview_failed, it.localizedMessage.orEmpty()))
            releaseMediaPlayer()
        }
    }

    private fun releaseMediaPlayer() {
        mediaPlayer?.release()
        mediaPlayer = null
    }

    private fun save() {
        AiTtsConfig.save(engine, binding.tieApiKey.text?.toString(), voice)
        // 不中断正在进行的朗读，只同步新的密钥/音色。
        ReadAloud.refreshAiTts()
        toastOnUi(R.string.ai_tts_saved)
        dismiss()
    }
}
