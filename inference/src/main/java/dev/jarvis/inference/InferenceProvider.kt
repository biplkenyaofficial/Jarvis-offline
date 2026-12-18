package dev.jarvis.inference

import kotlinx.coroutines.flow.Flow

interface InferenceProvider {
    val isReady: Boolean
    fun stream(prompt: String): Flow<String>
}
