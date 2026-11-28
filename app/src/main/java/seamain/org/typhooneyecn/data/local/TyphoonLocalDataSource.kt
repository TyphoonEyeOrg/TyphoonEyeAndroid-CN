package seamain.org.typhooneyecn.data.local

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import seamain.org.typhooneyecn.domain.model.Typhoon
import java.io.File

/**
 * Offline cache of the active list and fetched details.
 *
 * The cache is a handful of storms, so a single JSON file replaces the reference app's
 * Room table: same operations, no annotation processor. Writes go through a temp file
 * and a rename so a killed process never leaves a half-written cache behind.
 */
class TyphoonLocalDataSource(
    private val file: File,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    },
    private val now: () -> Long = System::currentTimeMillis
) {
    private val mutex = Mutex()

    @Serializable
    private data class Entry(val typhoon: Typhoon, val cachedAtEpochMs: Long)

    @Serializable
    private data class Snapshot(val entries: List<Entry> = emptyList())

    /** Newest first, like the reference DAO (`ORDER BY cachedAtEpochMs DESC`). */
    suspend fun getAll(): List<Typhoon> =
        read().entries.sortedByDescending { it.cachedAtEpochMs }.map { it.typhoon }

    suspend fun getById(id: String): Typhoon? =
        read().entries.firstOrNull { it.typhoon.id == id }?.typhoon

    suspend fun getCachedAtMs(id: String): Long? =
        read().entries.firstOrNull { it.typhoon.id == id }?.cachedAtEpochMs

    suspend fun latestCachedAtMs(): Long? =
        read().entries.maxOfOrNull { it.cachedAtEpochMs }

    suspend fun replaceAll(typhoons: List<Typhoon>) = mutex.withLock {
        val at = now()
        write(Snapshot(typhoons.map { Entry(it, at) }))
    }

    suspend fun upsert(typhoon: Typhoon) = mutex.withLock {
        val current = readUnlocked().entries.filterNot { it.typhoon.id == typhoon.id }
        write(Snapshot(current + Entry(typhoon, now())))
    }

    /** Used when the user withdraws privacy consent. */
    suspend fun clear() = mutex.withLock {
        withContext(Dispatchers.IO) { file.delete() }
        Unit
    }

    private suspend fun read(): Snapshot = mutex.withLock { readUnlocked() }

    private suspend fun readUnlocked(): Snapshot = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext Snapshot()
        runCatching { json.decodeFromString<Snapshot>(file.readText()) }
            .getOrElse { Snapshot() }
    }

    private suspend fun write(snapshot: Snapshot) = withContext(Dispatchers.IO) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(json.encodeToString(snapshot))
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
        Unit
    }
}
