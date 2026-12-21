package vn.smartfinance.ui.feature.guide

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import vn.smartfinance.core.logging.AppLogger
import vn.smartfinance.domain.guide.GuideUtterance
import java.util.Locale

enum class SpeakerStatus { LOADING, READY, NO_VIETNAMESE, UNAVAILABLE }

/**
 * Lồng tiếng Việt cho màn Hướng dẫn bằng bộ đọc văn bản có sẵn của máy (D111): không cần mạng,
 * không gửi chữ đi đâu, không tăng dung lượng APK. Mọi lời gọi TextToSpeech bọc runCatching ⇒ máy
 * không có bộ đọc hay thiếu giọng tiếng Việt thì màn hình vẫn đọc chữ bình thường.
 */
class VietnameseSpeaker(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var queue: List<GuideUtterance> = emptyList()
    private var rate = 1f

    var status by mutableStateOf(SpeakerStatus.LOADING)
        private set

    /** Câu đang đọc; null = đang im. */
    var current by mutableStateOf<GuideUtterance?>(null)
        private set

    // Callback chạy trên luồng của bộ đọc ⇒ chuyển về luồng chính trước khi đổi state Compose.
    private val progress = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            main.post { current = queue.firstOrNull { it.id == utteranceId } }
        }

        override fun onDone(utteranceId: String?) {
            main.post { if (queue.lastOrNull()?.id == utteranceId) stop() }
        }

        @Deprecated("Bắt buộc override trên API cũ")
        override fun onError(utteranceId: String?) {
            main.post { stop() }
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            main.post {
                stop()
                // Giọng tiếng Việt chưa tải về máy và không đọc qua mạng được ⇒ hướng dẫn cài giọng.
                if (errorCode in VOICE_MISSING_ERRORS) status = SpeakerStatus.NO_VIETNAMESE
            }
        }
    }

    private val tts: TextToSpeech? = runCatching { TextToSpeech(appContext, this) }
        .onFailure { AppLogger.w(TAG, "tts_create_failed") }
        .getOrNull()

    init {
        if (tts == null) status = SpeakerStatus.UNAVAILABLE
    }

    override fun onInit(result: Int) {
        val engine = tts
        status = if (result != TextToSpeech.SUCCESS || engine == null) {
            SpeakerStatus.UNAVAILABLE
        } else {
            runCatching {
                engine.setOnUtteranceProgressListener(progress)
                engine.setSpeechRate(rate)
            }
            languageStatus(engine)
        }
    }

    /** Người dùng vừa cài giọng tiếng Việt rồi quay lại ⇒ thử chọn giọng lần nữa. */
    fun recheckVoice() {
        val engine = tts ?: return
        if (status == SpeakerStatus.NO_VIETNAMESE) status = languageStatus(engine)
    }

    private fun languageStatus(engine: TextToSpeech): SpeakerStatus = runCatching {
        val lang = engine.setLanguage(VIETNAMESE)
        if (lang == TextToSpeech.LANG_MISSING_DATA || lang == TextToSpeech.LANG_NOT_SUPPORTED) {
            SpeakerStatus.NO_VIETNAMESE
        } else {
            preferOfflineVoice(engine)
            SpeakerStatus.READY
        }
    }.getOrDefault(SpeakerStatus.UNAVAILABLE)

    /** Chọn giọng tiếng Việt đã tải về máy (đọc không cần mạng) nếu có. */
    private fun preferOfflineVoice(engine: TextToSpeech) {
        engine.voices.orEmpty()
            .filter { it.locale.language == "vi" && !it.isNetworkConnectionRequired }
            .filterNot { TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED in it.features.orEmpty() }
            .minByOrNull { it.latency }
            ?.let(engine::setVoice)
    }

    /** Đọc lần lượt [items], thay cho những gì đang đọc. */
    fun play(items: List<GuideUtterance>) {
        val engine = tts ?: return
        if (status != SpeakerStatus.READY || items.isEmpty()) return
        queue = items
        runCatching {
            items.forEachIndexed { i, u ->
                engine.speak(u.text, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, u.id)
            }
        }.onFailure { AppLogger.w(TAG, "tts_speak_failed"); stop() }
    }

    fun stop() {
        runCatching { tts?.stop() }
        queue = emptyList()
        current = null
    }

    /** Tốc độ đọc (1 = bình thường); áp dụng cho các câu đọc sau. */
    fun setSpeed(value: Float) {
        rate = value
        runCatching { tts?.setSpeechRate(value) }
    }

    /** Mở trang cài dữ liệu giọng đọc của máy (để tải giọng tiếng Việt). */
    fun openVoiceInstaller(context: Context): Boolean = runCatching {
        context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

    fun shutdown() {
        stop()
        runCatching { tts?.shutdown() }
    }

    private companion object {
        const val TAG = "VietnameseSpeaker"
        val VIETNAMESE: Locale = Locale.forLanguageTag("vi-VN")
        val VOICE_MISSING_ERRORS = setOf(
            TextToSpeech.ERROR_NOT_INSTALLED_YET,
            TextToSpeech.ERROR_NETWORK,
            TextToSpeech.ERROR_NETWORK_TIMEOUT,
        )
    }
}

/** Tạo bộ đọc gắn với màn hình: dừng khi app xuống nền, giải phóng khi rời màn. */
@Composable
fun rememberVietnameseSpeaker(): VietnameseSpeaker {
    val context = LocalContext.current
    val speaker = remember { VietnameseSpeaker(context) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> speaker.stop()
                Lifecycle.Event.ON_RESUME -> speaker.recheckVoice()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            speaker.shutdown()
        }
    }
    return speaker
}
