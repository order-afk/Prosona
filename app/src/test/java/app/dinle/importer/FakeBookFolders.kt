package app.dinle.importer

import java.io.InputStream

/** Folders in memory. Document ids are paths, as Android's own storage provider makes them. */
class FakeBookFolders : BookFolders {
    class FakeFile(var bytes: ByteArray, var modified: Long?, var size: Long? = bytes.size.toLong(), var onOpen: () -> Unit = {})

    /** Path to file, for each folder uri. */
    val folders = HashMap<String, LinkedHashMap<String, FakeFile>>()
    val kept = LinkedHashSet<String>()
    val opened = ArrayList<String>()

    /** Folder uris that were renamed, deleted or had their access revoked. */
    val lost = HashSet<String>()

    /** Subfolder paths that cannot be listed. */
    val unreadable = HashSet<String>()

    fun folder(uri: String, vararg files: Pair<String, FakeFile>) {
        folders[uri] = linkedMapOf(*files)
    }

    override fun keepAccess(uri: String): Boolean = (uri !in lost).also { if (it) kept += uri }

    override fun releaseAccess(uri: String) {
        kept -= uri
    }

    override fun tree(uri: String): BookTree = object : BookTree {
        private fun files() = folders.getValue(uri)

        override fun root(): TreeEntry? = if (uri in lost || uri !in kept) null else TreeEntry("", uri.substringAfterLast('/'), isFolder = true)

        override fun children(folderId: String): List<TreeEntry>? {
            if (root() == null || folderId in unreadable) return null
            val prefix = if (folderId.isEmpty()) "" else "$folderId/"
            return files().keys.filter { it.startsWith(prefix) }.map { it.removePrefix(prefix).substringBefore('/') }.distinct().map { name ->
                val path = prefix + name
                files()[path]?.let { TreeEntry(path, name, isFolder = false, size = it.size, modified = it.modified) }
                    ?: TreeEntry(path, name, isFolder = true)
            }
        }

        override fun open(id: String): InputStream? {
            opened += id
            files().getValue(id).onOpen()
            if (uri in lost) throw SecurityException("Permission Denial")
            return files().getValue(id).bytes.inputStream()
        }
    }
}
