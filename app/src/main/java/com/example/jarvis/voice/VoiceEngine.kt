package com.example.jarvis.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class VoiceUiState(
    val isRecording: Boolean = false,
    val isSpeechAvailable: Boolean = false,
    val isTtsReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val transcript: String = "",
    val partialTranscript: String = "",
    val rmsLevel: Float = 0f,
    val statusMessage: String = "Tap Push-to-Talk to begin recording.",
    val uploadedAudioLabel: String? = null
)

/**
 * Push-to-talk Android SpeechRecognizer and TextToSpeech controller.
 * Never starts background/always-listening capture; strictly user-initiated.
 */
class VoiceEngine(private val context: Context) {
    private val appContext = context.applicationContext
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null

    private val _state = MutableStateFlow(
        VoiceUiState(isSpeechAvailable = SpeechRecognizer.isRecognitionAvailable(appContext))
    )
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(appContext) { status ->
            val ok = status == TextToSpeech.SUCCESS
            if (ok) {
                tts?.language = Locale.US
            }
            _state.value = _state.value.copy(isTtsReady = ok)
        }
    }

    fun startPushToTalk(languageTag: String = Locale.getDefault().toLanguageTag()) {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _state.value = _state.value.copy(
                isRecording = false,
                statusMessage = "Speech recognition service is not available on this device. You can type or edit commands directly."
            )
            return
        }
        stopListening()
        val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
        speechRecognizer = recognizer

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.value = _state.value.copy(
                    isRecording = true,
                    partialTranscript = "",
                    statusMessage = "RECORDING — Speak your command now…"
                )
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _state.value = _state.value.copy(rmsLevel = normalized)
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _state.value = _state.value.copy(isRecording = false, rmsLevel = 0f, statusMessage = "Processing speech…")
            }

            override fun onError(error: Int) {
                val msg = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech network error."
                    SpeechRecognizer.ERROR_NO_MATCH -> "No speech recognized. Try again or edit text."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
                    else -> "Speech recognition error ($error)."
                }
                _state.value = _state.value.copy(isRecording = false, rmsLevel = 0f, statusMessage = msg)
            }

            override fun onResults(results: Bundle?) {
                val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                _state.value = _state.value.copy(
                    isRecording = false,
                    rmsLevel = 0f,
                    transcript = best,
                    partialTranscript = "",
                    statusMessage = if (best.isNotBlank()) "Transcription ready. Review or edit before sending." else "No speech captured."
                )
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (partial.isNotBlank()) {
                    _state.value = _state.value.copy(partialTranscript = partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        runCatching {
            recognizer.startListening(intent)
        }.onFailure { err ->
            _state.value = _state.value.copy(
                isRecording = false,
                statusMessage = "Could not start microphone: ${err.localizedMessage}"
            )
        }
    }

    fun stopListening() {
        runCatching { speechRecognizer?.stopListening() }
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
        _state.value = _state.value.copy(isRecording = false, rmsLevel = 0f)
    }

    fun updateTranscript(edited: String) {
        _state.value = _state.value.copy(transcript = edited)
    }

    fun setUploadedAudioInfo(displayName: String) {
        _state.value = _state.value.copy(
            uploadedAudioLabel = displayName,
            statusMessage = "Loaded audio file '$displayName'. On-device Whisper model not yet installed — edit transcript below or run via push-to-talk."
        )
    }

    fun speak(text: String, rate: Float = 1.0f) {
        val engine = tts ?: return
        if (!_state.value.isTtsReady || text.isBlank()) return
        engine.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
        _state.value = _state.value.copy(isSpeaking = true)
        engine.speak(text.take(1500), TextToSpeech.QUEUE_FLUSH, null, "jarvis_tts_${System.currentTimeMillis()}")
    }

    fun stopSpeaking() {
        runCatching { tts?.stop() }
        _state.value = _state.value.copy(isSpeaking = false)
    }

    fun release() {
        stopListening()
        runCatching { tts?.shutdown() }
        tts = null
    }
}
