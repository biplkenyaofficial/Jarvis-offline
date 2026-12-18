package dev.jarvis.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class VoicePhase { IDLE, LISTENING, THINKING, SPEAKING, ERROR }

data class VoiceStatus(
    val phase: VoicePhase = VoicePhase.IDLE,
    val transcript: String = "",
    val message: String? = null
)

class VoiceController(
    context: Context,
    private val onFinalTranscript: (String) -> Unit
) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val _status = MutableStateFlow(VoiceStatus())
    val status: StateFlow<VoiceStatus> = _status.asStateFlow()
    private val tts = TextToSpeech(appContext, this)
    private var recognizer: SpeechRecognizer? = null
    private var speechRate = 1f
    private var pitch = 1f
    private var selectedVoiceName: String? = null
    private var speechCompletion: (() -> Unit)? = null
    private var offlineVoiceAvailable = false

    val availableVoices: List<Voice>
        get() = tts.voices.orEmpty().filterNot { it.isNetworkConnectionRequired }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onError(utteranceId: String?) {
                    _status.value = VoiceStatus(phase = VoicePhase.ERROR, message = "On-device speech could not be played.")
                }
                override fun onDone(utteranceId: String?) {
                    _status.value = VoiceStatus()
                    speechCompletion?.let { completion ->
                        speechCompletion = null
                        Handler(Looper.getMainLooper()).post(completion)
                    }
                }
            })
            tts.language = Locale.getDefault()
            val localVoice = availableVoices.firstOrNull()
            offlineVoiceAvailable = localVoice != null
            localVoice?.let(tts::setVoice)
            applySpeechSettings()
        }
    }

    fun configureSpeech(rate: Float, voicePitch: Float, voiceName: String?) {
        speechRate = rate.coerceIn(0.7f, 1.3f)
        pitch = voicePitch.coerceIn(0.7f, 1.4f)
        selectedVoiceName = voiceName
        applySpeechSettings()
    }

    fun startListening() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            !SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
        ) {
            _status.value = VoiceStatus(
                phase = VoicePhase.ERROR,
                message = "Offline speech recognition is not available on this device."
            )
            return
        }
        try {
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext).apply {
                setRecognitionListener(listener)
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
            _status.value = VoiceStatus(phase = VoicePhase.LISTENING)
            recognizer?.startListening(intent)
        } catch (error: RuntimeException) {
            _status.value = VoiceStatus(phase = VoicePhase.ERROR, message = error.message)
        }
    }

    fun stopListening() {
        recognizer?.stopListening()
    }

    fun speak(text: String, onComplete: (() -> Unit)? = null) {
        if (!offlineVoiceAvailable) {
            _status.value = VoiceStatus(
                phase = VoicePhase.ERROR,
                transcript = text,
                message = "No on-device text-to-speech voice is installed."
            )
            onComplete?.let { completion -> Handler(Looper.getMainLooper()).post { completion() } }
            return
        }
        speechCompletion = onComplete
        _status.value = VoiceStatus(phase = VoicePhase.SPEAKING, transcript = text)
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis-response")
    }

    fun setThinking(transcript: String) {
        _status.value = VoiceStatus(phase = VoicePhase.THINKING, transcript = transcript)
    }

    fun stopSpeaking() {
        tts.stop()
        if (_status.value.phase == VoicePhase.SPEAKING) _status.value = VoiceStatus()
    }

    fun close() {
        recognizer?.destroy()
        recognizer = null
        tts.stop()
        tts.shutdown()
    }

    private fun applySpeechSettings() {
        tts.setSpeechRate(speechRate)
        tts.setPitch(pitch)
        val voice = selectedVoiceName?.let { name -> availableVoices.firstOrNull { it.name == name } }
            ?: availableVoices.firstOrNull()
        voice?.let(tts::setVoice)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onError(error: Int) {
            _status.value = VoiceStatus(phase = VoicePhase.ERROR, message = "Offline listening ended (code $error).")
        }

        override fun onResults(results: Bundle?) {
            val transcript = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            _status.value = VoiceStatus(phase = VoicePhase.THINKING, transcript = transcript)
            if (transcript.isNotBlank()) onFinalTranscript(transcript)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val transcript = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            _status.value = VoiceStatus(phase = VoicePhase.LISTENING, transcript = transcript)
        }
    }
}
