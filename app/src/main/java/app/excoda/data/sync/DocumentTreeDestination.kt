package app.excoda.data.sync

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.io.OutputStream

class DocumentTreeDestination(private val contentResolver: ContentResolver, private val treeUri: Uri) :
    SyncDestination {

    private data class Child(val id: String, val name: String, val isDirectory: Boolean)

    private data class Created(val id: String, val uri: Uri)

    private val listings = mutableMapOf<String, MutableList<Child>>()

    override suspend fun ensureDirectory(remotePath: String) {
        segmentsOf(remotePath).fold(rootId()) { parent, segment -> childDirectory(parent, segment) }
    }

    override suspend fun localSizeOf(remotePath: String): Long? {
        val found = guarding { findDocument(remotePath) } ?: return null
        return guarding { sizeAt(found) }
    }

    @Suppress("TooGenericExceptionCaught")
    override suspend fun write(remotePath: String, name: String, bytes: (OutputStream) -> Unit) {
        val parentId = segmentsOf(remotePath).dropLast(1).fold(rootId()) { parent, segment ->
            childDirectory(parent, segment)
        }
        val part = createPart(parentId)
        var renamed = part.uri
        try {
            remember(parentId, part)
            streamFor(part.uri).use(bytes)
            dropExisting(parentId, name)
            renamed = renamePart(part, name)
            verifyRename(parentId, part, renamed, name)
        } catch (e: Exception) {
            val removed = deleteQuietly(part.uri) || (renamed != part.uri && deleteQuietly(renamed))
            if (removed) forget(parentId, part.id)
            throw e
        }
    }

    private fun verifyRename(parentId: String, part: Created, renamed: Uri, requested: String) {
        val reported = nameAt(renamed)
        if (reported != requested) throw renamedAway(requested, reported)
        val id = documentIdOf(renamed)
        listingOf(parentId).replaceAll { child ->
            if (child.id == part.id) child.copy(id = id, name = reported) else child
        }
    }

    private fun remember(parentId: String, created: Created) {
        listingOf(parentId).add(Child(created.id, PART_NAME, false))
    }

    private fun dropExisting(parentId: String, name: String) {
        val listing = listingOf(parentId)
        val doomed = listing.filter { it.name == name && !it.isDirectory }
        doomed.forEach { child ->
            if (!deleteQuietly(documentUri(child.id))) throw IOException("The provider refused to delete $name")
            listing.removeAll { it.id == child.id }
        }
        if (doomed.isEmpty()) return
        listings.remove(parentId)
        if (childrenOf(parentId).any { it.name == name && !it.isDirectory }) {
            throw IOException("$name survived its replacement")
        }
    }

    override suspend fun removePartDocuments() {
        sweep(rootId())
    }

    private fun sweep(parentId: String) {
        guarding { childrenOf(parentId) }.orEmpty().toList().forEach { child ->
            when {
                child.name == PART_NAME && !child.isDirectory ->
                    if (deleteQuietly(documentUri(child.id))) forget(parentId, child.id)

                child.isDirectory -> sweep(child.id)
            }
        }
    }

    private fun childDirectory(parentId: String, segment: String): String =
        childrenOf(parentId).firstOrNull { it.name == segment && it.isDirectory }?.id
            ?: adopt(create(parentId, DIRECTORY_MIME, segment), parentId, segment)

    private fun adopt(created: Created, parentId: String, segment: String): String {
        val reported = nameAt(created.uri)
        if (reported != segment) throw renamedAway(segment, reported)
        listingOf(parentId).add(Child(created.id, reported, true))
        return created.id
    }

    private fun renamedAway(requested: String, reported: String): IOException =
        IOException("The provider renamed $requested to $reported")

    private fun nameAt(document: Uri): String = requireAnswer(
        document,
        arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
    ) { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }

    private fun createPart(parentId: String): Created = create(parentId, OCTET_STREAM, PART_NAME)

    @Suppress("TooGenericExceptionCaught")
    private fun create(parentId: String, mimeType: String, displayName: String): Created = try {
        val created = DocumentsContract.createDocument(
            contentResolver,
            documentUri(parentId),
            mimeType,
            displayName,
        ) ?: throw IOException("The provider refused to create $displayName")
        Created(documentIdOf(created), created)
    } catch (e: CancellationException) {
        throw e
    } catch (e: NullPointerException) {
        throw IOException("The provider refused to create $displayName", e)
    }

    @Suppress("TooGenericExceptionCaught")
    private fun renamePart(part: Created, name: String): Uri = try {
        DocumentsContract.renameDocument(contentResolver, part.uri, name)
            ?: throw IOException(RENAME_REFUSED)
    } catch (e: CancellationException) {
        throw e
    } catch (e: NullPointerException) {
        throw IOException(RENAME_REFUSED, e)
    }

    private fun documentIdOf(document: Uri): String = document.pathSegments
        ?.lastOrNull()
        ?.takeIf { it.isNotEmpty() }
        ?: throw IOException(UNADDRESSABLE)

    private fun streamFor(partUri: Uri): OutputStream {
        val stream = contentResolver.openOutputStream(partUri, WRITE_MODE)
        return stream ?: throw IOException("The provider gave no stream for $partUri")
    }

    private fun findDocument(remotePath: String): Uri? {
        val segments = segmentsOf(remotePath)
        val parentId = segments.dropLast(1).fold(rootId()) { parent, segment ->
            childrenOf(parent).firstOrNull { it.name == segment }?.id ?: return null
        }
        return childrenOf(parentId).firstOrNull { it.name == segments.lastOrNull() }?.let {
            documentUri(it.id)
        }
    }

    private fun sizeAt(document: Uri): Long? {
        val projection = arrayOf(OpenableColumns.SIZE)
        return queryOne(document, projection) { cursor ->
            if (!cursor.moveToFirst()) {
                null
            } else {
                val column = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (column < 0 || cursor.isNull(column)) null else cursor.getLong(column)
            }
        }
    }

    private fun childrenOf(parentId: String): List<Child> = listingOf(parentId)

    private fun listingOf(parentId: String): MutableList<Child> = listings.getOrPut(parentId) {
        val listing = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
        requireAnswer(
            listing,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            ),
        ) { cursor -> rows(cursor) }.toMutableList()
    }

    private fun forget(parentId: String, childId: String) {
        listings[parentId]?.removeAll { it.id == childId }
    }

    private fun rows(cursor: Cursor): List<Child> {
        val id = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val name = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mime = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
        if (id < 0 || name < 0 || mime < 0) throw IOException(LISTING_INCOMPLETE)
        return buildList {
            while (cursor.moveToNext()) {
                childAt(cursor, id, name, mime)?.let { add(it) }
            }
        }
    }

    private fun childAt(cursor: Cursor, id: Int, name: Int, mime: Int): Child? {
        val rowId = cursor.getString(id)?.takeIf { it.isNotBlank() }
        val rowName = cursor.getString(name)?.takeIf { it.isNotBlank() }
        if (rowId == null || rowName == null) return null
        return Child(
            id = rowId,
            name = rowName,
            isDirectory = mime >= 0 && cursor.getString(mime) == DIRECTORY_MIME,
        )
    }

    private fun <T> queryOne(uri: Uri, projection: Array<String>, read: (Cursor) -> T?): T? = try {
        contentResolver.query(uri, projection, null, null, null)?.use { read(it) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun <T> requireAnswer(uri: Uri, projection: Array<String>, read: (Cursor) -> T?): T =
        guarding { contentResolver.query(uri, projection, null, null, null)?.use { read(it) } }
            ?: throw IOException(LISTING_REFUSED)

    private fun <T> guarding(block: () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun deleteQuietly(document: Uri): Boolean = try {
        DocumentsContract.deleteDocument(contentResolver, document)
        true
    } catch (_: Exception) {
        false
    }

    private fun segmentsOf(remotePath: String): List<String> {
        val parts = remotePath.split(PATH_SEPARATOR)
        return parts.filter { it.isNotEmpty() }
    }

    private fun documentUri(id: String): Uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)

    private fun rootId(): String = DocumentsContract.getTreeDocumentId(treeUri)

    companion object {
        const val PART_NAME = ".excoda-sync.part"
        private const val DIRECTORY_MIME = DocumentsContract.Document.MIME_TYPE_DIR
        private const val OCTET_STREAM = "application/octet-stream"
        private const val WRITE_MODE = "wt"
        private const val PATH_SEPARATOR = "/"
        private const val RENAME_REFUSED = "The provider refused to rename the part document"
        private const val UNADDRESSABLE = "The provider returned a document that cannot be addressed"
        private const val LISTING_REFUSED = "The provider refused to answer a listing"
        private const val LISTING_INCOMPLETE = "The provider omitted a required listing column"
    }
}
