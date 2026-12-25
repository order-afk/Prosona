package app.dinle.qa

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.dinle.DinleApp
import app.dinle.backup.ExportResult
import app.dinle.importer.BatchOutcome
import app.dinle.importer.BatchSummary
import app.dinle.importer.ImportResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import java.io.File
import java.io.FileNotFoundException
import java.util.zip.ZipFile

/** Issue #75 on the app's own database, files and Storage Access Framework calls: sync, and what a backup says of it. */
@RunWith(AndroidJUnit4::class)
class FolderSyncTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val app: DinleApp get() = ApplicationProvider.getApplicationContext()
    private val batch get() = app.container.batchImporter
    private val shared: File by lazy { File(tmp.root, FOLDER).apply { mkdirs() } }
    private val treeUri: Uri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, FOLDER)

    @Before
    fun setUp() {
        QaDevice.setUp()
        FolderProvider.root = tmp.root
        val info = ProviderInfo().apply {
            authority = AUTHORITY
            exported = true
            grantUriPermissions = true
            readPermission = android.Manifest.permission.MANAGE_DOCUMENTS
            writePermission = android.Manifest.permission.MANAGE_DOCUMENTS
        }
        FrontProvider.folder = Robolectric.buildContentProvider(FolderProvider::class.java).create(info).get()
        Robolectric.buildContentProvider(FrontProvider::class.java).create(info)
        File(shared, "one.epub").writeBytes(firstBook)
        File(shared, "Series/two.epub").apply { parentFile!!.mkdirs() }.writeBytes(epub(2))
        File(shared, "notes.txt").writeText("no book")
    }

    @After
    fun tearDown() {
        runBlocking {
            app.container.bookRepository.observeBooks().first().forEach { app.container.epubImporter.delete(it.id) }
        }
        File(app.filesDir, "import").deleteRecursively()
        QaDevice.reset()
    }

    /** Built once: a ZIP carries the time it was made, and other bytes are another book. */
    private val firstBook: ByteArray by lazy { epub(1) }

    private fun epub(n: Int) = Fixtures.epub("Book $n", "en", listOf("Book number $n has a sentence of its own."))

    private fun outcomeOf(start: () -> Unit): BatchOutcome = runBlocking {
        start()
        val outcome = withTimeout(30_000) { batch.state.first { it.progress == null && it.outcome != null } }.outcome!!
        batch.outcomeShown()
        outcome
    }

    private fun summaryOf(start: () -> Unit): BatchSummary = (outcomeOf(start) as BatchOutcome.Finished).summary

    @Test
    fun aLinkedFolderIsSyncedKeptOutOfBackupsAndMayGoAway() = runBlocking {
        assertEquals(BatchSummary(added = 2), summaryOf { batch.linkFolder(treeUri.toString()) })
        val kept = app.contentResolver.persistedUriPermissions.single()
        assertEquals(treeUri, kept.uri)
        assertTrue(kept.isReadPermission)
        assertFalse("read only", kept.isWritePermission)
        assertEquals(BatchSummary(alreadyPresent = 2), summaryOf(batch::sync))

        val books = app.container.bookRepository.observeBooks().first()
        val removed = books.single { it.title == "Book 1" }
        app.container.epubImporter.delete(removed.id)
        assertEquals(BatchSummary(alreadyPresent = 1, removedEarlier = 1), summaryOf(batch::sync))
        val ledger = File(app.filesDir, "import/ledger.json").readText()
        assertTrue("the ledger is what a backup could leak: $ledger", ledger.contains(FOLDER) && ledger.contains(removed.id.value))

        for (withBooks in listOf(false, true)) {
            val target = File(tmp.root, "backup-$withBooks")
            val done = app.container.backupService.export(Uri.fromFile(target), withBooks) as ExportResult.Done
            assertEquals(1, done.summary.books)
            val texts = if (withBooks) {
                ZipFile(target).use { zip ->
                    zip.entries().asSequence().flatMap { listOf(it.name, zip.getInputStream(it).readBytes().toString(Charsets.ISO_8859_1)) }.toList()
                }
            } else {
                listOf(target.readText())
            }
            assertTrue("a backup with the other book", texts.any { "Book 2" in it })
            for (secret in listOf("content:", AUTHORITY, FOLDER, "ledger", removed.id.value)) {
                assertFalse("\"$secret\" in a backup, books=$withBooks", texts.any { secret in it })
            }
        }

        val again = app.container.epubImporter.importFrom("one.epub") { firstBook.inputStream() }
        assertEquals(ImportResult.Imported(removed.id), again)
        assertEquals(BatchSummary(alreadyPresent = 2), summaryOf(batch::sync))

        assertTrue(shared.renameTo(File(tmp.root, "Renamed")))
        assertEquals(BatchOutcome.FolderUnavailable, outcomeOf(batch::sync))
        assertEquals("the library stays", 2, app.container.bookRepository.observeBooks().first().size)

        batch.unlinkFolder()
        withTimeout(10_000) { app.container.importLedger.folder.first { it == null } }
        assertNull(app.container.importLedger.linkedFolder())
        withTimeout(10_000) { while (app.contentResolver.persistedUriPermissions.isNotEmpty()) delay(20) }
    }

    /**
     * Robolectric's resolver asks the way Android did before version 8, which DocumentsProvider refuses. This one answers
     * in its place and passes the question on as a phone would.
     */
    class FrontProvider : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? =
            folder.query(uri, projection, null, null)

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? = folder.openFile(uri, mode)

        override fun getType(uri: Uri): String? = folder.getType(uri)

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

        companion object {
            lateinit var folder: FolderProvider
        }
    }

    /** A folder of real files, as ExternalStorageProvider serves them: a document id is the path. */
    class FolderProvider : DocumentsProvider() {
        override fun onCreate(): Boolean = true

        override fun queryRoots(projection: Array<out String>?): Cursor = MatrixCursor(emptyArray())

        override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor =
            MatrixCursor(COLUMNS).also { it.add(existing(documentId)) }

        override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor =
            MatrixCursor(COLUMNS).also { c -> existing(parentDocumentId).listFiles()!!.sorted().forEach { c.add(it) } }

        override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor =
            ParcelFileDescriptor.open(existing(documentId), ParcelFileDescriptor.MODE_READ_ONLY)

        override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean =
            documentId == parentDocumentId || documentId.startsWith("$parentDocumentId/")

        private fun existing(id: String): File = File(root, id).takeIf { it.exists() } ?: throw FileNotFoundException(id)

        private fun MatrixCursor.add(file: File) {
            val type = if (file.isDirectory) Document.MIME_TYPE_DIR else "application/octet-stream"
            addRow(arrayOf(file.relativeTo(root).path, file.name, type, file.length(), file.lastModified()))
        }

        companion object {
            lateinit var root: File
        }
    }

    private companion object {
        const val AUTHORITY = "app.dinle.qa.folder"
        const val FOLDER = "MyBookFolder"
        val COLUMNS = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED,
        )
    }
}
