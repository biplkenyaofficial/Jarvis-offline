package dev.jarvis

import android.Manifest
import android.content.ActivityNotFoundException
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import dev.jarvis.core.memory.ChatMessage
import dev.jarvis.core.memory.ChatThread
import dev.jarvis.core.memory.MemoryRepository
import dev.jarvis.core.memory.VoiceTrigger
import dev.jarvis.core.prompt.PromptBuilder
import dev.jarvis.core.routing.IntentRouter
import dev.jarvis.inference.LocalModelManager
import dev.jarvis.inference.ModelStatus
import dev.jarvis.ui.JarvisScreen
import dev.jarvis.voice.VoiceController
import dev.jarvis.voice.VoiceStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private lateinit var memory: MemoryRepository
    private lateinit var modelManager: LocalModelManager
    private lateinit var voiceController: VoiceController
    private val router = IntentRouter()
    private var modelStatus by mutableStateOf(ModelStatus())
    private var messages by mutableStateOf<List<ChatMessage>>(emptyList())
    private var threads by mutableStateOf<List<ChatThread>>(emptyList())
    private var triggers by mutableStateOf<List<VoiceTrigger>>(emptyList())
    private var voiceStatus by mutableStateOf(VoiceStatus())
    private var voiceNames by mutableStateOf<List<String>>(emptyList())
    private var selectedVoice by mutableStateOf<String?>(null)
    private var speechRate = 1f
    private var speechPitch = 1f
    private var activeThreadId: String? = null
    private var liveChatActive = false
    private var muted = false

    private val modelPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            lifecycleScope.launch {
                modelStatus = ModelStatus(message = "Importing local model…")
                modelStatus = withContext(Dispatchers.IO) { modelManager.importModel(uri) }
            }
        }
    }

    private val audioPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) voiceController.startListening()
        else voiceStatus = VoiceStatus(message = "Microphone permission is required for voice input.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val application = application as JarvisApplication
        memory = application.memory
        modelManager = LocalModelManager(this)
        voiceController = VoiceController(this) { transcript ->
            lifecycleScope.launch { processText(transcript, speakResponse = liveChatActive) }
        }
        lifecycleScope.launch {
            modelManager.status.collectLatest { modelStatus = it }
        }
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { modelManager.restoreSavedModel() }
        }
        lifecycleScope.launch {
            memory.threads.collectLatest { loaded ->
                threads = loaded
                if (activeThreadId == null && loaded.isNotEmpty()) selectThread(loaded.first().id)
            }
        }
        lifecycleScope.launch {
            memory.triggers.collectLatest { triggers = it }
        }
        lifecycleScope.launch {
            voiceController.status.collectLatest { voiceStatus = it }
        }
        lifecycleScope.launch {
            selectedVoice = memory.preference(PREFERENCE_VOICE)
            speechPitch = memory.preference(PREFERENCE_PITCH)?.toFloatOrNull() ?: 1f
            speechRate = memory.preference(PREFERENCE_RATE)?.toFloatOrNull() ?: 1f
            voiceController.configureSpeech(speechRate, speechPitch, selectedVoice)
            kotlinx.coroutines.delay(750)
            voiceNames = voiceController.availableVoices.map { it.name }
        }

        setContent {
            JarvisScreen(
                modelStatus = modelStatus,
                messages = messages,
                threads = threads,
                triggers = triggers,
                voiceStatus = voiceStatus,
                voiceNames = voiceNames,
                selectedVoice = selectedVoice,
                speechRate = speechRate,
                speechPitch = speechPitch,
                onPickModel = { modelPicker.launch(arrayOf("*/*")) },
                onSend = { text -> lifecycleScope.launch { processText(text, speakResponse = false) } },
                onThreadSelected = ::selectThread,
                onNewChat = {
                    activeThreadId = null
                    messages = emptyList()
                },
                onConfigureVoice = ::configureVoice,
                onSaveTrigger = { phrase, response ->
                    lifecycleScope.launch { memory.saveTrigger(phrase, response) }
                },
                onDeleteTrigger = { phrase -> lifecycleScope.launch { memory.deleteTrigger(phrase) } },
                onMic = ::requestVoiceInput,
                onStartLive = {
                    liveChatActive = true
                    muted = false
                    requestVoiceInput()
                },
                onStopLive = {
                    liveChatActive = false
                    voiceController.stopListening()
                    voiceController.stopSpeaking()
                },
                onMute = ::toggleMute,
                onVoiceSelected = ::selectVoice
            )
        }
    }

    override fun onDestroy() {
        if (::voiceController.isInitialized) voiceController.close()
        super.onDestroy()
    }

    private fun selectThread(id: String) {
        activeThreadId = id
        lifecycleScope.launch {
            messages = memory.messages(id).first()
        }
    }

    private suspend fun processText(text: String, speakResponse: Boolean): String {
        val threadId = activeThreadId ?: memory.createThread(text).also { activeThreadId = it }
        memory.addMessage(threadId, "user", text)
        messages = memory.messages(threadId).first()
        val result = router.route(text, memory.triggersSnapshot())
        val reply = when (result) {
            is dev.jarvis.core.routing.RouteResult.Handled -> {
                var actionReply = result.response
                result.intent?.let { intent ->
                    try {
                        startActivity(intent)
                    } catch (error: ActivityNotFoundException) {
                        actionReply = "No app on this device can handle that action. ${error.message ?: ""}".trim()
                    }
                }
                actionReply
            }
            dev.jarvis.core.routing.RouteResult.NotHandled -> {
                if (modelManager.isReady) {
                    val generated = StringBuilder()
                    val prompt = PromptBuilder.fromConversation(memory.messages(threadId).first())
                    try {
                        modelManager.stream(prompt).collect { part ->
                            generated.append(part)
                            messages = memory.messages(threadId).first() +
                                ChatMessage(threadId = threadId, role = "assistant", content = generated.toString(), createdAt = System.currentTimeMillis())
                        }
                        generated.toString().ifBlank { "I couldn't generate a response from the local model." }
                    } catch (error: Exception) {
                        "The local model stopped responding: ${error.message ?: "unknown error"}"
                    }
                } else {
                    "I'm in intent-only mode. I can handle alarms, email drafts, and your saved voice triggers. Load a local model for open-ended chat."
                }
            }
        }
        memory.addMessage(threadId, "assistant", reply)
        messages = memory.messages(threadId).first()
        if (speakResponse && liveChatActive && !muted) {
            voiceController.speak(reply) {
                if (liveChatActive && !muted) requestVoiceInput()
            }
        }
        return reply
    }

    private fun requestVoiceInput() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            voiceController.startListening()
        } else {
            audioPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun toggleMute() {
        muted = !muted
        if (muted) {
            voiceController.stopSpeaking()
            voiceController.stopListening()
        } else if (liveChatActive) {
            requestVoiceInput()
        }
    }

    private fun configureVoice(rate: Float, pitch: Float, voice: String?) {
        speechRate = rate
        speechPitch = pitch
        selectedVoice = voice
        voiceController.configureSpeech(rate, pitch, voice)
        lifecycleScope.launch {
            memory.savePreference(PREFERENCE_RATE, rate.toString())
            memory.savePreference(PREFERENCE_PITCH, pitch.toString())
            memory.savePreference(PREFERENCE_VOICE, voice.orEmpty())
        }
    }

    private fun selectVoice(voice: String?) {
        selectedVoice = voice
        voiceController.configureSpeech(speechRate, speechPitch, voice)
        lifecycleScope.launch { memory.savePreference(PREFERENCE_VOICE, voice.orEmpty()) }
    }

    companion object {
        private const val PREFERENCE_VOICE = "tts_voice"
        private const val PREFERENCE_PITCH = "tts_pitch"
        private const val PREFERENCE_RATE = "tts_rate"
    }
}
