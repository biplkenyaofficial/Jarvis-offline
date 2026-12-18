package dev.jarvis

import android.app.Application
import dev.jarvis.core.memory.JarvisDatabase
import dev.jarvis.core.memory.MemoryRepository

class JarvisApplication : Application() {
    val database by lazy { JarvisDatabase.create(this) }
    val memory by lazy { MemoryRepository(database) }
}
