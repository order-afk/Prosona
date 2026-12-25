package app.dinle.importer

import android.content.ContentResolver
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Log
import androidx.core.net.toUri
import java.io.InputStream

/** Access to folders by uri; a seam, so that sync is tested without Android. */
interface BookFolders {
    /** Keeps read access across restarts. False when the provider does not allow that. */
    fun keepAccess(uri: String): Boolean

    fun releaseAccess(uri: String)

    fun tree(uri: String): BookTree
}

/** Issue #75: the folder the user picked with ACTION_OPEN_DOCUMENT_TREE. Read-only, and no storage permission. */
class SafBookFolders(private val contentResolver: ContentResolver) : BookFolders {
    override fun keepAccess(uri: String): Boolean = try {
        contentResolver.takePersistableUriPermission(uri.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        true
    } catch (e: SecurityException) {
        Log.w(TAG, "access to the folder cannot be kept", e)
        false
    }

    override fun releaseAccess(uri: String) {
        try {
            contentResolver.releasePersistableUriPermission(uri.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            Log.i(TAG, "access to the folder was already gone")
        }
    }

    override fun tree(uri: String): BookTree = SafBookTree(contentResolver, uri.toUri())

    private companion object {
        const val TAG = "SafBookFolders"
    }
}

private class SafBookTree(private val contentResolver: ContentResolver, private val treeUri: Uri) : BookTree {
    override fun root(): TreeEntry? = readable {
        val id = DocumentsContract.getTreeDocumentId(treeUri)
        rows(DocumentsContract.buildDocumentUriUsingTree(treeUri, id))?.firstOrNull()
    }

    override fun children(folderId: String): List<TreeEntry>? = readable {
        rows(DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, folderId))
    }

    override fun open(id: String): InputStream? =
        contentResolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(treeUri, id))

    private fun rows(uri: Uri): List<TreeEntry>? = contentResolver.query(uri, COLUMNS, null, null, null)?.use { c ->
        buildList { while (c.moveToNext()) entry(c)?.let(::add) }
    }

    /** By name, not position: a provider may leave out columns it does not know. */
    private fun entry(c: Cursor): TreeEntry? {
        val mimeType = c.text(Document.COLUMN_MIME_TYPE)
        return TreeEntry(
            id = c.text(Document.COLUMN_DOCUMENT_ID) ?: return null,
            name = c.text(Document.COLUMN_DISPLAY_NAME).orEmpty(),
            isFolder = mimeType == Document.MIME_TYPE_DIR,
            size = c.number(Document.COLUMN_SIZE),
            // Some providers say 0 for "unknown"; a file can then never be told apart from a changed one.
            modified = c.number(Document.COLUMN_LAST_MODIFIED)?.takeIf { it > 0 },
            mimeType = mimeType,
        )
    }

    private fun Cursor.text(column: String): String? = getColumnIndex(column).takeIf { it >= 0 }?.let(::getString)

    private fun Cursor.number(column: String): Long? = getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let(::getLong)

    /**
     * Revoked access is a SecurityException; a folder that was moved or deleted is an IllegalArgumentException or no
     * cursor at all, depending on the Android version and the provider, whose own failures also land here.
     */
    private fun <T> readable(block: () -> T?): T? = try {
        block()
    } catch (e: Exception) {
        Log.w(TAG, "folder not readable: ${e.javaClass.simpleName}")
        null
    }

    private companion object {
        const val TAG = "SafBookTree"
        val COLUMNS: Array<String> = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
        )
    }
}
