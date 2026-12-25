package app.dinle.importer

import android.util.Log
import app.dinle.core.backup.BackupJson
import app.dinle.core.backup.JsonArray
import app.dinle.core.backup.JsonNumber
import app.dinle.core.backup.JsonObject
import app.dinle.core.backup.JsonString
import app.dinle.core.backup.JsonValue
import app.dinle.core.pdf.PdfRejection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** The one folder the user linked. [uri] is a SAF tree uri: it means nothing on another phone, so it is never backed up. */
data class LinkedFolder(val uri: String, val name: String)

/** What a sync learned about one file of the linked folder; valid while its [size] and [modified] stay the same. */
data class SyncedFile(
    val size: Long,
    val modified: Long,
    val contentHash: String,
    /** The file is no readable book: its reason, so an unchanged broken file is reported without being read again. */
    val failure: ImportResult? = null,
)

/**
 * Issue #75: what book import has to remember beside the library itself: the linked folder, which of its files are
 * already dealt with, and the books the user removed, so that a sync does not bring those back.
 *
 * A file of its own, outside Room (the schema stays at v5) and outside Settings (which backups export). Every write
 * replaces the file atomically; an unreadable one reads as empty, because the library never depends on it.
 */
class ImportLedger(private val file: File, private val appVersion: Int) {
    private data class State(
        val folder: LinkedFolder? = null,
        /** By document id, for [folder] only. */
        val files: Map<String, SyncedFile> = emptyMap(),
        /** Content hashes. They outlive the folder: a removed book stays removed when another folder is linked. */
        val removed: Set<String> = emptySet(),
    )

    private val mutex = Mutex()
    private val state = MutableStateFlow<State?>(null)

    val folder: Flow<LinkedFolder?> = state.onStart { load() }.filterNotNull().map { it.folder }.distinctUntilChanged()

    suspend fun linkedFolder(): LinkedFolder? = load().folder

    suspend fun files(): Map<String, SyncedFile> = load().files

    suspend fun isRemoved(contentHash: String): Boolean = contentHash in load().removed

    /** What is known about the files is kept only when the very same folder is linked again (its access was lost). */
    suspend fun link(folder: LinkedFolder) = update { s ->
        s.copy(folder = folder, files = if (s.folder?.uri == folder.uri) s.files else emptyMap())
    }

    suspend fun unlink() = update { it.copy(folder = null, files = emptyMap()) }

    /** Ignored when [folderUri] is no longer the linked folder. */
    suspend fun saveFiles(folderUri: String, files: Map<String, SyncedFile>) = bestEffort { s ->
        if (s.folder?.uri == folderUri) s.copy(files = files) else s
    }

    suspend fun addRemoved(contentHash: String) = bestEffort { it.copy(removed = it.removed + contentHash) }

    suspend fun forgetRemoved(contentHash: String) = bestEffort { it.copy(removed = it.removed - contentHash) }

    /** Deleting or adding a book has to work even when the note about it cannot be written (a full disk). */
    private suspend fun bestEffort(change: (State) -> State) {
        try {
            update(change)
        } catch (e: IOException) {
            Log.w(TAG, "import ledger not updated", e)
        }
    }

    private suspend fun load(): State = state.value ?: mutex.withLock { loadLocked() }

    private suspend fun loadLocked(): State = state.value ?: withContext(Dispatchers.IO) { read() }.also { state.value = it }

    private suspend fun update(change: (State) -> State) {
        mutex.withLock {
            val before = loadLocked()
            val after = change(before)
            if (after == before) return@withLock
            withContext(Dispatchers.IO) { write(after) }
            state.value = after
        }
    }

    private fun read(): State {
        if (!file.isFile) return State()
        return try {
            decode(BackupJson.parse(file.readText(Charsets.UTF_8)))
        } catch (e: Exception) {
            Log.w(TAG, "import ledger unreadable, treated as empty: ${e.javaClass.simpleName}")
            State()
        }
    }

    private fun write(s: State) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        try {
            tmp.writeText(BackupJson.write(encode(s)), Charsets.UTF_8)
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } finally {
            tmp.delete()
        }
    }

    private fun encode(s: State): JsonValue = JsonObject(
        buildMap {
            put("version", BackupJson.number(VERSION))
            put("app", BackupJson.number(appVersion))
            s.folder?.let { put("folder", JsonObject(mapOf("uri" to JsonString(it.uri), "name" to JsonString(it.name)))) }
            put("removed", JsonArray(s.removed.map(::JsonString)))
            put("files", JsonObject(s.files.mapValues { (_, f) -> encodeFile(f) }))
        },
    )

    private fun encodeFile(f: SyncedFile): JsonValue = JsonObject(
        buildMap {
            put("size", BackupJson.number(f.size))
            put("modified", BackupJson.number(f.modified))
            put("hash", JsonString(f.contentHash))
            when (val failure = f.failure) {
                is ImportResult.Rejected -> put("rejected", JsonString(failure.reason.name))
                is ImportResult.Failed -> put("failed", JsonString(failure.reason))
                else -> Unit
            }
        },
    )

    private fun decode(root: JsonValue): State {
        val fields = (root as? JsonObject)?.fields.orEmpty()
        val folder = (fields["folder"] as? JsonObject)?.fields?.let { f ->
            f.text("uri")?.let { LinkedFolder(it, f.text("name").orEmpty()) }
        }
        val removed = (fields["removed"] as? JsonArray)?.items.orEmpty()
            .mapNotNullTo(LinkedHashSet()) { (it as? JsonString)?.value?.takeIf(HASH::matches) }
        // Another version of the app may read a file this one could not: broken files get a new chance after an update.
        val sameApp = (fields["app"] as? JsonNumber)?.toInt() == appVersion
        val files = (fields["files"] as? JsonObject)?.fields.orEmpty().mapNotNull { (id, row) ->
            decodeFile(row)?.takeIf { it.failure == null || sameApp }?.let { id to it }
        }.toMap()
        return State(folder, if (folder == null) emptyMap() else files, removed)
    }

    private fun decodeFile(row: JsonValue): SyncedFile? {
        val fields = (row as? JsonObject)?.fields ?: return null
        val failure = fields.text("rejected")?.let { name -> PdfRejection.entries.firstOrNull { it.name == name } }?.let { ImportResult.Rejected(it) }
            ?: fields.text("failed")?.let { ImportResult.Failed(it, unreadableBook = true) }
        return SyncedFile(
            size = (fields["size"] as? JsonNumber)?.toLong() ?: return null,
            modified = (fields["modified"] as? JsonNumber)?.toLong() ?: return null,
            contentHash = fields.text("hash")?.takeIf(HASH::matches) ?: return null,
            failure = failure,
        )
    }

    private fun Map<String, JsonValue>.text(key: String): String? = (this[key] as? JsonString)?.value

    private companion object {
        const val TAG = "ImportLedger"
        const val VERSION = 1
        val HASH = Regex("[0-9a-f]{64}")
    }
}
