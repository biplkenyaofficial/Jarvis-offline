package dev.jarvis.inference

import android.content.Context
import android.net.Uri
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.IOException
import java.util.UUID

data class ModelStatus(
    val ready: Boolean = false,
    val name: String? = null,
    val sizeBytes: Long = 0,
    val availableRamBytes: Long? = null,
    val message: String = "Intent-only mode"
)

class LocalModelManager(context: Context) : InferenceProvider {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val _status = MutableStateFlow(ModelStatus())
    val status: StateFlow<ModelStatus> = _status.asStateFlow()
    @Volatile private var inference: LlmInference? = null

    override val isReady: Boolean get() = inference != null

    suspend fun restoreSavedModel() {
        val savedPath = preferences.getString(MODEL_PATH, null) ?: return
        val model = File(savedPath)
        if (model.isFile && model.length() <= MAX_MODEL_BYTES) {
            load(model)
        } else {
            preferences.edit().remove(MODEL_PATH).apply()
            _status.value = ModelStatus(message = "Saved model is unavailable; intent-only mode")
        }
    }

    suspend fun importModel(uri: Uri): ModelStatus {
        val name = (appContext.contentResolver.query(
            uri,
            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: "local-model.task").substringAfterLast('/')
        if (!name.endsWith(".task", ignoreCase = true) && !name.endsWith(".bin", ignoreCase = true)) {
            _status.value = _status.value.copy(message = "Choose a .task or .bin model file")
            return _status.value
        }

        val destination = File(File(File(appContext.filesDir, "models"), UUID.randomUUID().toString()), sanitize(name))
        destination.parentFile?.mkdirs()
        return try {
            val input = appContext.contentResolver.openInputStream(uri)
                ?: throw IOException("The selected model could not be opened.")
            input.use { source ->
                destination.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var total = 0L
                    while (true) {
                        val read = source.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_MODEL_BYTES) {
                            throw IOException("Models must be 1.5 GB or smaller.")
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }
            load(destination)
            if (inference != null) {
                val previousPath = preferences.getString(MODEL_PATH, null)
                preferences.edit().putString(MODEL_PATH, destination.absolutePath).apply()
                previousPath?.let { File(it).takeIf { oldModel -> oldModel != destination }?.delete() }
            } else {
                destination.delete()
            }
            _status.value
        } catch (error: Exception) {
            destination.delete()
            _status.value = _status.value.copy(
                message = "Model could not be loaded: ${error.message ?: "unknown error"}"
            )
            _status.value
        }
    }

    private suspend fun load(model: File) {
        inferenceMutex.withLock {
            inference?.close()
            inference = null
            _status.value = ModelStatus(message = "Loading local model…")
            try {
                val options = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(model.absolutePath)
                    .setMaxTokens(MAX_RESPONSE_TOKENS)
                    .build()
                inference = LlmInference.createFromOptions(appContext, options)
                _status.value = ModelStatus(
                    ready = true,
                    name = model.nameWithoutExtension,
                    sizeBytes = model.length(),
                    availableRamBytes = availableRamBytes(),
                    message = "Local model ready"
                )
            } catch (error: OutOfMemoryError) {
                inference = null
                _status.value = ModelStatus(message = "Not enough available memory to load this model.")
            } catch (error: Exception) {
                inference = null
                _status.value = ModelStatus(message = "Model could not be loaded: ${error.message ?: "unknown error"}")
            }
        }
    }

    override fun stream(prompt: String) = flow {
        inferenceMutex.withLock {
            callbackFlow {
                val engine = inference ?: run {
                    close(IllegalStateException("No local model is loaded."))
                    return@callbackFlow
                }
                try {
                    val boundedPrompt = fitPromptToTokenBudget(engine, prompt)
                    engine.generateResponseAsync(boundedPrompt) { partial, done ->
                        trySend(partial)
                        if (done) close()
                    }
                } catch (error: Exception) {
                    close(error)
                }
                awaitClose { }
            }.collect { emit(it) }
        }
    }

    private fun availableRamBytes(): Long {
        val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val memoryInfo = android.app.ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)
        return memoryInfo.availMem
    }

    private fun fitPromptToTokenBudget(engine: LlmInference, prompt: String): String {
        if (engine.sizeInTokens(prompt) <= PROMPT_TOKEN_BUDGET) return prompt

        val headerEnd = prompt.indexOf('\n')
        val header = if (headerEnd >= 0) prompt.substring(0, headerEnd) else ""
        val body = if (headerEnd >= 0) prompt.substring(headerEnd + 1) else prompt
        val bodyCodePoints = body.codePointCount(0, body.length)
        var low = 0
        var high = bodyCodePoints
        var best = header
        while (low <= high) {
            val count = (low + high) / 2
            val start = body.offsetByCodePoints(0, bodyCodePoints - count)
            val suffix = body.substring(start)
            val candidate = if (header.isEmpty()) suffix else "$header\n$suffix"
            if (engine.sizeInTokens(candidate) <= PROMPT_TOKEN_BUDGET) {
                best = candidate
                low = count + 1
            } else {
                high = count - 1
            }
        }
        return best
    }

    companion object {
        const val MAX_CONTEXT_TOKENS = 512
        const val MAX_MODEL_BYTES = 1_500_000_000L
        private const val PROMPT_TOKEN_BUDGET = 384
        private const val MAX_RESPONSE_TOKENS = MAX_CONTEXT_TOKENS - PROMPT_TOKEN_BUDGET
        private const val PREFERENCES = "jarvis_local_model"
        private const val MODEL_PATH = "model_path"
        private val inferenceMutex = Mutex()

        private fun sanitize(name: String): String =
            name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(120).ifBlank { "local-model.task" }
    }
}
