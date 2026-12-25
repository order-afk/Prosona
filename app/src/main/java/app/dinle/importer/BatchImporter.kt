package app.dinle.importer

import android.net.Uri
import android.util.Log
import app.dinle.core.backup.BackupFormat
import app.dinle.core.model.BookId
import app.dinle.data.BookRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream

/** A file to import; [name] may ask a document provider, so it is only called off the main thread. */
class ImportFile(val name: () -> String?, val open: () -> InputStream?)

/** [total] is null while the folder is still being searched. */
data class BatchProgress(val done: Int = 0, val total: Int? = null, val stopping: Boolean = false)

/** [result] is [ImportResult.Failed] or [ImportResult.Rejected]. */
data class FailedFile(val name: String?, val result: ImportResult)

data class BatchSummary(
    val added: Int = 0,
    val alreadyPresent: Int = 0,
    /** Left out because the user removed these books from the library earlier. */
    val removedEarlier: Int = 0,
    val failed: List<FailedFile> = emptyList(),
    val stopped: Boolean = false,
    /** Some subfolders could not be searched. */
    val incomplete: Boolean = false,
) {
    val files: Int get() = added + alreadyPresent + removedEarlier + failed.size
}

sealed interface BatchOutcome {
    data class Finished(val summary: BatchSummary) : BatchOutcome

    /** The linked folder is gone or may no longer be read. What was added before stays. */
    data object FolderUnavailable : BatchOutcome
}

data class BatchState(val progress: BatchProgress? = null, val outcome: BatchOutcome? = null)

/**
 * Issue #75: imports several picked files, or the new files of the linked folder, one after the other through
 * [EpubImporter]. One batch at a time, in the app's scope: opening a book does not end it.
 *
 * Sync only ever adds. A file that left the folder is not even looked for in the library.
 */
class BatchImporter(
    private val scope: CoroutineScope,
    private val importer: EpubImporter,
    private val books: BookRepository,
    private val ledger: ImportLedger,
    private val folders: BookFolders,
) {
    private val _state = MutableStateFlow(BatchState())
    val state: StateFlow<BatchState> = _state.asStateFlow()

    /**
     * A flag, not a cancelled coroutine: a file whose copy is complete is still written whole, so stopping never leaves
     * a book file without its row, and the summary counts exactly what was added.
     */
    @Volatile
    private var stopRequested = false

    fun importUris(uris: List<Uri>): Unit = importFiles(uris.map(importer::picked))

    fun importFiles(files: List<ImportFile>) {
        if (files.isEmpty()) return
        start(BatchProgress(total = files.size)) { importPicked(files) }
    }

    fun sync(): Unit = start(BatchProgress()) { syncFolder() }

    /** Links the folder the user just picked instead of any earlier one, then syncs it. */
    fun linkFolder(uri: String): Unit = start(BatchProgress()) {
        if (link(uri)) syncFolder() else BatchOutcome.FolderUnavailable
    }

    /** The books stay, and so does the list of removed ones. */
    fun unlinkFolder() {
        scope.launch {
            val old = ledger.linkedFolder() ?: return@launch
            try {
                ledger.unlink()
                folders.releaseAccess(old.uri)
            } catch (e: IOException) {
                Log.w(TAG, "folder not unlinked", e)
            }
        }
    }

    fun stop() {
        stopRequested = true
        _state.update { s -> s.copy(progress = s.progress?.copy(stopping = true)) }
    }

    fun outcomeShown(): Unit = _state.update { it.copy(outcome = null) }

    private fun start(first: BatchProgress, batch: suspend () -> BatchOutcome?) {
        while (true) {
            val before = _state.value
            if (before.progress != null) return
            if (_state.compareAndSet(before, BatchState(progress = first))) break
        }
        stopRequested = false
        scope.launch {
            var outcome: BatchOutcome? = null
            try {
                outcome = batch()
            } finally {
                _state.value = BatchState(outcome = outcome)
            }
        }
    }

    private suspend fun link(uri: String): Boolean {
        val old = ledger.linkedFolder()
        if (!folders.keepAccess(uri)) return false
        val linked = try {
            folders.tree(uri).root()?.let { ledger.link(LinkedFolder(uri, it.name)) } != null
        } catch (e: IOException) {
            Log.w(TAG, "folder not linked", e)
            false
        }
        if (!linked) {
            if (old?.uri != uri) folders.releaseAccess(uri)
            return false
        }
        // Android limits how many of these an app may hold.
        if (old != null && old.uri != uri) folders.releaseAccess(old.uri)
        return true
    }

    private suspend fun importPicked(files: List<ImportFile>): BatchOutcome {
        val tally = Tally()
        for ((i, file) in files.withIndex()) {
            if (stopRequested) break
            val name = file.name()
            val result = guarded { importer.importFrom(name) { file.open()?.let(::Stoppable) } } ?: break
            tally.count(name, result)
            progress(i + 1, files.size)
        }
        return BatchOutcome.Finished(tally.summary(stopped = tally.files < files.size))
    }

    private suspend fun syncFolder(): BatchOutcome? {
        val folder = ledger.linkedFolder() ?: return null
        val tree = folders.tree(folder.uri)
        val scan = try {
            FolderScanner.scan(tree) { if (stopRequested) throw StoppedException() }
        } catch (_: StoppedException) {
            return BatchOutcome.Finished(BatchSummary(stopped = true))
        } ?: return BatchOutcome.FolderUnavailable

        val total = scan.files.size
        progress(0, total)
        val known = ledger.files()
        val current = HashMap<String, SyncedFile>()
        val tally = Tally()
        var unsaved = 0
        for ((i, file) in scan.files.withIndex()) {
            if (stopRequested) break
            val cached = known[file.id]?.takeIf { it.size == file.size && it.modified == file.modified }
            if (cached == null || !countUnchanged(file, cached, tally)) {
                val synced = guardedSync { importer.importSynced(file.name) { tree.open(file.id)?.let(::Stoppable) } } ?: break
                // The folder can go away under a running sync; hundreds of "cannot open" lines would hide that.
                if (synced.contentHash == null && tree.root() == null) return BatchOutcome.FolderUnavailable
                tally.count(file.name, synced.result)
                file.synced(synced)?.let { current[file.id] = it }
                if (++unsaved >= SAVE_EVERY) {
                    // A killed process then repeats a few files, not a whole library.
                    ledger.saveFiles(folder.uri, known + current)
                    unsaved = 0
                }
            } else {
                current[file.id] = cached
            }
            progress(i + 1, total)
        }
        val stopped = tally.files < total
        // Files that left the folder are forgotten, but only by a sync that saw all of it.
        ledger.saveFiles(folder.uri, if (scan.complete && !stopped) current else known + current)
        return BatchOutcome.Finished(tally.summary(stopped = stopped, incomplete = !scan.complete))
    }

    /** Counts a file that did not change since [cached] without opening it. False: it has to be imported after all. */
    private suspend fun countUnchanged(file: TreeEntry, cached: SyncedFile, tally: Tally): Boolean {
        val missing = books.isEpubMissing(idOf(cached))
        val result = when {
            missing == false -> ImportResult.Duplicate(idOf(cached))
            // Restored from a backup and waiting for this very file, even if the user had removed it before.
            missing == true -> return false
            ledger.isRemoved(cached.contentHash) -> null
            cached.failure != null -> cached.failure
            // Neither in the library nor removed by the user.
            else -> return false
        }
        tally.count(file.name, result)
        return true
    }

    private fun idOf(file: SyncedFile) = BookId(BackupFormat.bookIdFor(file.contentHash))

    /** What to remember about a file just read; null when the next sync should read it again. */
    private fun TreeEntry.synced(import: SyncedImport): SyncedFile? {
        val failure = import.result.takeIf { it is ImportResult.Failed || it is ImportResult.Rejected }
        // A full disk is not the file's fault.
        if (failure is ImportResult.Failed && !failure.unreadableBook) return null
        return SyncedFile(size ?: return null, modified ?: return null, import.contentHash ?: return null, failure)
    }

    private fun progress(done: Int, total: Int) = _state.update { s -> s.copy(progress = s.progress?.copy(done = done, total = total)) }

    private suspend fun guarded(import: suspend () -> ImportResult): ImportResult? =
        guardedSync { SyncedImport(null, import()) }?.result

    /** One bad file never ends the batch. Null: the user stopped while it was being copied. */
    private suspend fun guardedSync(import: suspend () -> SyncedImport): SyncedImport? = try {
        import()
    } catch (_: StoppedException) {
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "file not imported", e)
        SyncedImport(null, ImportResult.Failed(e.javaClass.simpleName))
    }

    /** Counts files; a null result is a book the user removed earlier. */
    private class Tally {
        private var added = 0
        private var present = 0
        private var removed = 0
        private val failed = ArrayList<FailedFile>()
        val files: Int get() = added + present + removed + failed.size

        fun count(name: String?, result: ImportResult?) {
            when (result) {
                null -> removed++
                is ImportResult.Imported, is ImportResult.Rehydrated -> added++
                is ImportResult.Duplicate -> present++
                is ImportResult.Failed, is ImportResult.Rejected -> failed += FailedFile(name, result)
            }
        }

        fun summary(stopped: Boolean, incomplete: Boolean = false) =
            BatchSummary(added, present, removed, failed.toList(), stopped, incomplete)
    }

    /** A CancellationException, so [EpubImporter] does not report the file as unreadable. */
    private class StoppedException : CancellationException("import stopped")

    /** Ends a long copy at the next read. */
    private inner class Stoppable(input: InputStream) : FilterInputStream(input) {
        override fun read(): Int {
            checkStop()
            return super.read()
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            checkStop()
            return super.read(b, off, len)
        }

        private fun checkStop() {
            if (stopRequested) throw StoppedException()
        }
    }

    private companion object {
        const val TAG = "BatchImporter"
        const val SAVE_EVERY = 25
    }
}
