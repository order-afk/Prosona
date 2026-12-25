package app.dinle.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream

class FolderScannerTest {
    private fun tree(children: (String) -> List<TreeEntry>?): BookTree = object : BookTree {
        override fun root() = TreeEntry("root", "Books", isFolder = true)
        override fun children(folderId: String) = children(folderId)
        override fun open(id: String): InputStream? = throw AssertionError("a scan opens no file")
    }

    private fun file(name: String, mimeType: String? = null) = TreeEntry("f/$name", name, isFolder = false, mimeType = mimeType)
    private fun folder(id: String) = TreeEntry(id, id.substringAfterLast('/'), isFolder = true)

    @Test
    fun `only EPUB and PDF files are found, by name in any case or by type`() {
        val listing = listOf(
            file("a.epub"), file("B.EPUB"), file("c.PDF"), file("İstanbul.pdf"), file("cloud", "application/epub+zip"),
            file("notes.txt"), file("cover.jpg", "image/jpeg"), file("epub"), file("a.epub.part"),
            // Android's trash and macOS's shadow files.
            file(".trashed-1799999999-old.epub"), file("._a.epub"), folder("root/.thumbnails"),
        )
        val scan = FolderScanner.scan(tree { if (it == "root") listing else throw AssertionError("hidden folder read: $it") })!!
        assertEquals(listOf("a.epub", "B.EPUB", "c.PDF", "İstanbul.pdf", "cloud"), scan.files.map { it.name })
        assertTrue(scan.complete)
    }

    @Test
    fun `subfolders are read down to the limit and the rest is reported`() {
        val scan = FolderScanner.scan(tree { id -> listOf(TreeEntry("$id/b.epub", "b.epub", false), folder("$id/sub")) })!!
        assertEquals(FolderScanner.MAX_DEPTH + 1, scan.files.size)
        assertFalse(scan.complete)
    }

    @Test
    fun `a folder that contains itself ends`() {
        val scan = FolderScanner.scan(tree { listOf(folder("root"), folder("loop"), file("a.epub")) })!!
        assertEquals(listOf("a.epub"), scan.files.map { it.name })
        assertTrue(scan.complete)
    }

    @Test
    fun `looping links with a new id on every level stay bounded`() {
        var listed = 0
        val scan = FolderScanner.scan(tree { id -> listed++; (1..20).map { folder("$id/$it") } })!!
        assertTrue("$listed", listed <= FolderScanner.MAX_FOLDERS)
        assertFalse(scan.complete)
    }

    @Test
    fun `an unreadable subfolder is skipped, an unreadable root is no scan`() {
        val scan = FolderScanner.scan(tree { if (it == "root") listOf(folder("locked"), file("a.pdf")) else null })!!
        assertEquals(listOf("a.pdf"), scan.files.map { it.name })
        assertFalse(scan.complete)
        assertNull(FolderScanner.scan(tree { null }))
    }
}
