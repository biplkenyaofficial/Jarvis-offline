package dev.jarvis.core.prompt

import dev.jarvis.core.memory.ChatMessage

object PromptBuilder {
    fun fromConversation(messages: List<ChatMessage>): String = buildString {
        appendLine("You are Jarvis, a helpful personal assistant that runs entirely offline. Keep replies concise.")
        messages.takeLast(12).forEach { message ->
            val speaker = if (message.role == "user") "User" else "Jarvis"
            appendLine("$speaker: ${message.content.trim()}")
        }
        append("Jarvis:")
    }
}
