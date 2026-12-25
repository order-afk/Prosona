package app.dinle.importer

import android.content.ContentResolver
import app.dinle.core.model.BookId
import app.dinle.core.pdf.PdfRejection
import app.dinle.data.BookRepository
import app.dinle.data.ChapterTextCache
import app.dinle.data.PositionRepository
import app.dinle.data.db.PositionEntity
import app.dinle.importer.FakeBookFolders.FakeFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/** Issue #75: several files at once and the linked folder, on the real import pipeline with an in-memory library. */
class BatchImporterTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val dao = InMemoryBookDao()
    private val positions = NoPositionsDao()
    private val books = BookRepository(dao)
    private val reader = FakePdfReader(mapOf(text("one") to PdfImportFixtures.document(1)))
    private val folders = FakeBookFolders()
    private val booksDir: File by lazy { tmp.newFolder("books") }
    private lateinit var ledger: ImportLedger
    private lateinit var importer: EpubImporter
    private lateinit var batch: BatchImporter

    @Before
    fun setUp() = restart()

    /** The app starts again: only what is on disk is left. */
    private fun restart(appVersion: Int = 1) {
        ledger = ImportLedger(File(tmp.root, "import/ledger.json"), appVersion)
        importer = EpubImporter(
            contentResolver = object : ContentResolver(null) {},
            booksDir = booksDir,
            coversDir = File(tmp.root, "covers"),
            books = books,
            positions = PositionRepository(positions, scope),
            cache = ChapterTextCache(books),
            pdf = PdfImporter(reader, File(tmp.root, "pdftext"), File(tmp.root, "covers")),
            ledger = ledger,
        )
        batch = BatchImporter(scope, importer, books, ledger, folders)
    }

    @After
    fun tearDown() = scope.cancel()

    private fun text(tag: String) = String(PdfImportFixtures.pdfBytes(tag), Charsets.ISO_8859_1)
    private fun epub(n: Int) = PdfImportFixtures.epubBytes("Book number $n has a sentence of its own.")
    private fun file(name: String, bytes: ByteArray) = ImportFile({ name }) { bytes.inputStream() }

    private fun outcomeOf(start: () -> Unit): BatchOutcome = runBlocking {
        start()
        val outcome = withTimeout(20_000) { batch.state.first { it.progress == null && it.outcome != null } }.outcome!!
        batch.outcomeShown()
        outcome
    }

    private fun summaryOf(start: () -> Unit): BatchSummary = (outcomeOf(start) as BatchOutcome.Finished).summary

    /** Opens are counted per sync. */
    private fun sync(): BatchSummary {
        folders.opened.clear()
        return summaryOf(batch::sync)
    }

    // --- several files ---

    @Test
    fun `picked files are added, known ones counted and bad ones listed without ending the batch`() {
        reader.rejections[text("scan")] = PdfRejection.SCANNED_OR_EMPTY
        reader.rejections[text("locked")] = PdfRejection.ENCRYPTED
        val summary = summaryOf {
            batch.importFiles(
                listOf(
                    file("1.epub", epub(1)),
                    file("scan.pdf", PdfImportFixtures.pdfBytes("scan")),
                    file("broken.epub", "not a zip".toByteArray()),
                    ImportFile({ "gone.epub" }) { throw SecurityException("revoked") },
                    ImportFile({ "crash.epub" }) { throw IllegalStateException("provider bug") },
                    file("locked.pdf", PdfImportFixtures.pdfBytes("locked")),
                    file("1 copy.epub", epub(1)),
                    file("one.pdf", PdfImportFixtures.pdfBytes("one")),
                ),
            )
        }
        assertEquals(2, summary.added)
        assertEquals(1, summary.alreadyPresent)
        assertEquals(listOf("scan.pdf", "broken.epub", "gone.epub", "crash.epub", "locked.pdf"), summary.failed.map { it.name })
        assertEquals(ImportResult.Rejected(PdfRejection.SCANNED_OR_EMPTY), summary.failed[0].result)
        assertFalse(summary.stopped)
        assertEquals(2, dao.books.size)
        assertEquals("no leftovers", 2, booksDir.list()!!.size)
    }

    @Test
    fun `stopping ends the batch in the middle of a copy and leaves no half book`() {
        val summary = summaryOf {
            batch.importFiles(
                listOf(
                    file("1.epub", epub(1)),
                    ImportFile({ "2.epub" }) { epub(2).inputStream().also { batch.stop() } },
                    file("3.epub", epub(3)),
                ),
            )
        }
        assertEquals(BatchSummary(added = 1, stopped = true), summary)
        assertEquals(1, dao.books.size)
        assertEquals(1, booksDir.list()!!.size)
        // The next batch is not born stopped.
        assertEquals(2, summaryOf { batch.importFiles(listOf(file("2.epub", epub(2)), file("3.epub", epub(3)))) }.added)
    }

    // --- the linked folder ---

    @Test
    fun `linking a folder adds its books, also from subfolders, and is remembered`() {
        folders.folder("tree/Books", "a.epub" to FakeFile(epub(1), 10), "sub/deep/b.pdf" to FakeFile(PdfImportFixtures.pdfBytes("one"), 10), "c.txt" to FakeFile(epub(3), 10))
        assertEquals(BatchSummary(added = 2), summaryOf { batch.linkFolder("tree/Books") })
        restart()
        assertEquals(LinkedFolder("tree/Books", "Books"), runBlocking { ledger.folder.first() })
    }

    @Test
    fun `unchanged files are not opened again, changed ones are`() {
        val a = FakeFile(epub(1), 10)
        val b = FakeFile(epub(2), 10)
        val c = FakeFile(epub(3), 10)
        folders.folder("tree/Books", "a.epub" to a, "b.epub" to b, "c.epub" to c)
        assertEquals(3, summaryOf { batch.linkFolder("tree/Books") }.added)
        restart()
        assertEquals(BatchSummary(alreadyPresent = 3), sync())
        assertEquals(emptyList<String>(), folders.opened)

        a.modified = 20 // Touched only: the content hash still knows it.
        b.bytes = epub(20) + ByteArray(1) // Another size.
        b.size = b.bytes.size.toLong()
        assertEquals(BatchSummary(added = 1, alreadyPresent = 2), sync())
        assertEquals(listOf("a.epub", "b.epub"), folders.opened)
        // Both are known by their new size and time now.
        assertEquals(3, sync().alreadyPresent)
        assertEquals(emptyList<String>(), folders.opened)
    }

    @Test
    fun `a file without a size or time is compared by its content every time`() {
        folders.folder("tree/Books", "a.epub" to FakeFile(epub(1), modified = null), "b.epub" to FakeFile(epub(2), 10, size = null))
        assertEquals(2, summaryOf { batch.linkFolder("tree/Books") }.added)
        assertEquals(BatchSummary(alreadyPresent = 2), sync())
        assertEquals(2, folders.opened.size)
    }

    @Test
    fun `a file that left the folder leaves the library alone`() {
        folders.folder("tree/Books", "a.epub" to FakeFile(epub(1), 10), "b.epub" to FakeFile(epub(2), 10))
        summaryOf { batch.linkFolder("tree/Books") }
        val id = dao.books.keys.first()
        runBlocking { positions.upsert(PositionEntity(id, 0, 5, "MANUAL", 1L)) }
        folders.folders.getValue("tree/Books").clear()
        assertEquals(BatchSummary(), sync())
        assertEquals(2, dao.books.size)
        assertEquals(1, positions.saved.size)
        assertEquals(2, booksDir.list()!!.size)
        assertEquals(emptyMap<String, SyncedFile>(), runBlocking { ledger.files() })
    }

    @Test
    fun `a removed book stays removed until the user picks its file again`() = runBlocking {
        folders.folder("tree/Books", "a.epub" to FakeFile(epub(1), 10))
        summaryOf { batch.linkFolder("tree/Books") }
        val id = BookId(dao.books.keys.single())
        importer.delete(id)
        restart()
        assertEquals(BatchSummary(removedEarlier = 1), sync())
        assertEquals("known without opening it", emptyList<String>(), folders.opened)

        // Also when the file was touched, and in another folder.
        folders.folder("tree/Other", "copy.epub" to FakeFile(epub(1), 99))
        assertEquals(BatchSummary(removedEarlier = 1), summaryOf { batch.linkFolder("tree/Other") })
        assertTrue(dao.books.isEmpty())
        assertEquals(0, booksDir.list()!!.size)

        assertEquals(BatchSummary(added = 1), summaryOf { batch.importFiles(listOf(file("a.epub", epub(1)))) })
        assertEquals(BatchSummary(alreadyPresent = 1), sync())
        // Forgotten for good: a book that then goes missing some other way is added like any new one.
        assertFalse(ledger.isRemoved(dao.books.getValue(id.value).contentHash!!))
    }

    @Test
    fun `a single picked file also brings a removed book back`() = runBlocking {
        val id = (importer.importFrom("a.epub") { epub(1).inputStream() } as ImportResult.Imported).id
        // From before v1.3, not hashed yet: the file itself still tells.
        dao.books[id.value] = dao.books.getValue(id.value).copy(contentHash = null)
        importer.delete(id)
        assertNull(importer.importSynced("a.epub") { epub(1).inputStream() }.result)
        assertEquals(ImportResult.Imported(id), importer.importFrom("a.epub") { epub(1).inputStream() })
        importer.delete(id)
        assertNull(importer.importSynced("a.epub") { epub(1).inputStream() }.result)
    }

    @Test
    fun `a book restored from a backup gets its file from the folder without a second look`() = runBlocking {
        folders.folder("tree/Books", "a.epub" to FakeFile(epub(1), 10))
        summaryOf { batch.linkFolder("tree/Books") }
        val id = dao.books.keys.single()
        dao.books[id] = dao.books.getValue(id).copy(epubMissing = true, filePath = "")
        assertEquals(BatchSummary(added = 1), sync())
        assertEquals(false, books.isEpubMissing(BookId(id)))
    }

    @Test
    fun `a removed book that a backup brings back gets its file from the folder again`() {
        folders.folder("tree/Books", "a.epub" to FakeFile(epub(1), 10))
        summaryOf { batch.linkFolder("tree/Books") }
        val id = dao.books.keys.single()
        val restored = dao.books.getValue(id).copy(epubMissing = true, filePath = "")
        runBlocking { importer.delete(BookId(id)) }
        assertEquals(BatchSummary(removedEarlier = 1), sync())
        dao.books[id] = restored
        assertEquals(BatchSummary(added = 1), sync())
    }

    @Test
    fun `a broken file is reported again without being read again, until it or the app changes`() {
        reader.rejections[text("scan")] = PdfRejection.SCANNED_OR_EMPTY
        val scan = FakeFile(PdfImportFixtures.pdfBytes("scan"), 10)
        val flaky = FakeFile(epub(1), 10, onOpen = { throw IOException("card reader") })
        folders.folder("tree/Books", "scan.pdf" to scan, "bad.epub" to FakeFile("junk".toByteArray(), 10), "flaky.epub" to flaky)
        assertEquals(3, summaryOf { batch.linkFolder("tree/Books") }.failed.size)
        flaky.onOpen = {}
        val again = sync()
        assertEquals("a read error is worth another try", listOf("flaky.epub"), folders.opened)
        assertEquals(1, again.added)
        assertEquals(listOf("scan.pdf", "bad.epub"), again.failed.map { it.name })
        assertEquals(ImportResult.Rejected(PdfRejection.SCANNED_OR_EMPTY), again.failed[0].result)

        restart(appVersion = 2)
        sync()
        assertEquals(listOf("scan.pdf", "bad.epub"), folders.opened)
    }

    @Test
    fun `stopping a sync keeps what it did and what was known before`() {
        val c = FakeFile(epub(3), 10)
        folders.folder("tree/Books", "a.epub" to FakeFile(epub(1), 10), "b.epub" to FakeFile(epub(2), 10))
        summaryOf { batch.linkFolder("tree/Books") }
        folders.folder("tree/Books", "c.epub" to c, "a.epub" to FakeFile(epub(1), 10), "b.epub" to FakeFile(epub(2), 10))
        c.onOpen = { batch.stop() }
        assertEquals(BatchSummary(stopped = true), sync())
        c.onOpen = {}
        assertEquals(BatchSummary(added = 1, alreadyPresent = 2), sync())
        assertEquals(listOf("c.epub"), folders.opened)
    }

    @Test
    fun `a lost folder is said so, before and during a sync, and linking it again goes on`() {
        val b = FakeFile(epub(2), 10)
        folders.folder("tree/Books", "a.epub" to FakeFile(epub(1), 10))
        summaryOf { batch.linkFolder("tree/Books") }
        folders.lost += "tree/Books"
        assertEquals(BatchOutcome.FolderUnavailable, outcomeOf(batch::sync))
        assertEquals(1, dao.books.size)
        assertEquals(BatchOutcome.FolderUnavailable, outcomeOf { batch.linkFolder("tree/Books") })

        folders.lost.clear()
        folders.folders.getValue("tree/Books")["b.epub"] = b
        b.onOpen = { folders.lost += "tree/Books" }
        assertEquals(BatchOutcome.FolderUnavailable, outcomeOf(batch::sync))

        folders.lost.clear()
        b.onOpen = {}
        folders.opened.clear()
        assertEquals(BatchSummary(added = 1, alreadyPresent = 1), summaryOf { batch.linkFolder("tree/Books") })
        assertEquals("the same folder keeps what is known", listOf("b.epub"), folders.opened)
    }

    @Test
    fun `an unreadable subfolder is mentioned and what is known about it is kept`() {
        folders.folder("tree/Books", "a.epub" to FakeFile(epub(1), 10), "sub/b.epub" to FakeFile(epub(2), 10))
        summaryOf { batch.linkFolder("tree/Books") }
        folders.unreadable += "sub"
        assertEquals(BatchSummary(alreadyPresent = 1, incomplete = true), sync())
        folders.unreadable.clear()
        assertEquals(BatchSummary(alreadyPresent = 2), sync())
        assertEquals(emptyList<String>(), folders.opened)
    }

    @Test
    fun `switching and unlinking release access and forget the files but not the removed books`() = runBlocking {
        folders.folder("tree/Books", "a.epub" to FakeFile(epub(1), 10), "b.epub" to FakeFile(epub(2), 10))
        folders.folder("tree/Other", "a.epub" to FakeFile(epub(2), 10))
        summaryOf { batch.linkFolder("tree/Books") }
        val removed = dao.books.values.first().let { importer.delete(BookId(it.id)); it.contentHash!! }

        // The same name, size and time in another folder is another file.
        assertEquals(BatchSummary(alreadyPresent = 1), summaryOf { batch.linkFolder("tree/Other") })
        assertEquals(setOf("tree/Other"), folders.kept)

        batch.unlinkFolder()
        withTimeout(20_000) { ledger.folder.first { it == null } }
        withTimeout(20_000) { while (folders.kept.isNotEmpty()) kotlinx.coroutines.delay(10) }
        assertEquals(emptyMap<String, SyncedFile>(), ledger.files())
        assertEquals(1, dao.books.size)
        assertTrue(ledger.isRemoved(removed))
    }

    @Test
    fun `a damaged ledger costs a slower sync, never the library`() {
        folders.folder("tree/Books", "a.epub" to FakeFile(epub(1), 10))
        summaryOf { batch.linkFolder("tree/Books") }
        File(tmp.root, "import/ledger.json").writeText("{\"files\":")
        restart()
        assertNull(runBlocking { ledger.folder.first() })
        assertEquals(BatchSummary(alreadyPresent = 1), summaryOf { batch.linkFolder("tree/Books") })
        assertNotNull(dao.books.values.single())
    }
}
