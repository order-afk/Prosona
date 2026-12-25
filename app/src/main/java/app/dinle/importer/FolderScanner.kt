package app.dinle.importer

import java.io.InputStream

/** One document of a folder. [size] and [modified] are null when the provider does not know them. */
data class TreeEntry(
    val id: String,
    val name: String,
    val isFolder: Boolean,
    val size: Long? = null,
    val modified: Long? = null,
    val mimeType: String? = null,
)

/** A folder the user chose. Nothing here throws for a folder that cannot be read; opening a file may. */
interface BookTree {
    /** The chosen folder itself; null when it is gone or may no longer be read. */
    fun root(): TreeEntry?

    /** Null when the folder cannot be listed. */
    fun children(folderId: String): List<TreeEntry>?

    fun open(id: String): InputStream?
}

/** The book files found; not [complete] when some subfolders could not be read or were beyond the limits. */
data class FolderScan(val files: List<TreeEntry>, val complete: Boolean)

/** Finds the EPUB and PDF files of a folder. Lists only; no file is opened. */
object FolderScanner {
    /** Levels of subfolders below the chosen folder. */
    const val MAX_DEPTH: Int = 8

    /**
     * A folder linked into itself has a new document id on every level (the ids are paths), so the ids alone do not
     * stop it and the depth alone lets it branch: this bounds the whole walk.
     */
    const val MAX_FOLDERS: Int = 2_000

    /** Null when the chosen folder itself cannot be read. [checkStop] may throw to end the walk. */
    fun scan(tree: BookTree, checkStop: () -> Unit = {}): FolderScan? {
        val root = tree.root()?.takeIf { it.isFolder } ?: return null
        val files = LinkedHashMap<String, TreeEntry>()
        val seen = hashSetOf(root.id)
        val queue = ArrayDeque(listOf(root.id to 0))
        var complete = true
        while (queue.isNotEmpty()) {
            checkStop()
            val (id, depth) = queue.removeFirst()
            val children = tree.children(id)
            if (children == null) {
                if (depth == 0) return null
                complete = false
                continue
            }
            for (child in children) {
                when {
                    // Hidden: Android's own ".trashed-…" files and ".thumbnails", macOS's "._Book.epub".
                    child.name.startsWith(".") -> Unit
                    !child.isFolder -> if (isBook(child)) files.putIfAbsent(child.id, child)
                    child.id in seen -> Unit
                    depth >= MAX_DEPTH || seen.size >= MAX_FOLDERS -> complete = false
                    else -> {
                        seen += child.id
                        queue += child.id to depth + 1
                    }
                }
            }
        }
        return FolderScan(files.values.toList(), complete)
    }

    private fun isBook(entry: TreeEntry): Boolean =
        entry.name.substringAfterLast('.', "").lowercase() in EXTENSIONS || entry.mimeType in MIME_TYPES

    private val EXTENSIONS = setOf("epub", "pdf")
    private val MIME_TYPES = setOf("application/epub+zip", "application/pdf")
}
