/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 Heidrun contributors
*
* This program is free software: you can redistribute it and/or modify
* it under the terms of the GNU General Public License as published by
* the Free Software Foundation, either version 3 of the License, or
* (at your option) any later version.
*
* This program is distributed in the hope that it will be useful,
* but WITHOUT ANY WARRANTY; without even the implied warranty of
* MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
* GNU General Public License for more details.
*
* You should have received a copy of the GNU General Public License
* along with this program.  If not, see <http://www.gnu.org/licenses/>.
*/

package fail.terrible.dev.heidrun

import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import org.robolectric.Robolectric
import java.io.File

/**
 * A folder someone could pick for their logs, kept in [dir], as the phone's file picker hands one
 * over: a tree address whose documents are named by their path under it.
 */
class FolderProvider : DocumentsProvider() {
    companion object {
        const val AUTHORITY = "fail.terrible.dev.heidrun.test.folders"
        @JvmStatic lateinit var dir: File
        /** When set, every request is refused as one without permission would be. */
        @JvmStatic @Volatile var refuse = false
        /**
         * When set, opening a document to write to it fails, as a full disk would. One opened to
         * be written over is emptied first, as Android empties it on opening.
         */
        @JvmStatic @Volatile var failWrites = false

        /** Registers the provider over [folder]; the tree address to pick. */
        fun install(folder: File): Uri {
            dir = folder.apply { mkdirs() }
            refuse = false
            failWrites = false
            val info = ProviderInfo().apply {
                authority = AUTHORITY
                exported = true
                grantUriPermissions = true
                readPermission = android.Manifest.permission.MANAGE_DOCUMENTS
                writePermission = android.Manifest.permission.MANAGE_DOCUMENTS
            }
            Front.docs = Robolectric.buildContentProvider(FolderProvider::class.java).create(info).get()
            // Registered last, so it's the one the resolver asks.
            Robolectric.buildContentProvider(Front::class.java).create(AUTHORITY)
            return DocumentsContract.buildTreeDocumentUri(AUTHORITY, "root")
        }
    }

    /**
     * What the resolver asks. Robolectric hands a provider a query in the form from before
     * Android 8, which a documents provider refuses, so this passes it on as Android does now.
     */
    class Front : android.content.ContentProvider() {
        companion object { @JvmStatic lateinit var docs: FolderProvider }
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? =
            docs.query(uri, projection, null as android.os.Bundle?, null)
        override fun call(method: String, arg: String?, extras: android.os.Bundle?) = docs.call(method, arg, extras)
        override fun openFile(uri: Uri, mode: String) = docs.openFile(uri, mode)
        override fun getType(uri: Uri) = docs.getType(uri)
        override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? = null
        override fun update(uri: Uri, values: android.content.ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    }

    private val docColumns = arrayOf(
        Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
        Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_FLAGS,
    )

    private fun fileOf(docId: String): File {
        if (refuse) throw SecurityException("no permission")
        return if (docId == "root") dir else File(dir, docId.removePrefix("root/"))
    }

    private fun idOf(f: File): String = if (f == dir) "root" else "root/" + f.relativeTo(dir).path.replace('\\', '/')

    private fun guard() { if (refuse) throw SecurityException("no permission") }

    private fun row(c: MatrixCursor, f: File) {
        c.newRow()
            .add(Document.COLUMN_DOCUMENT_ID, idOf(f))
            .add(Document.COLUMN_DISPLAY_NAME, if (f == dir) "logs" else f.name)
            .add(Document.COLUMN_MIME_TYPE, if (f.isDirectory) Document.MIME_TYPE_DIR else "text/plain")
            .add(Document.COLUMN_SIZE, f.length())
            .add(Document.COLUMN_LAST_MODIFIED, f.lastModified())
            .add(Document.COLUMN_FLAGS, Document.FLAG_SUPPORTS_WRITE or Document.FLAG_SUPPORTS_DELETE or Document.FLAG_SUPPORTS_RENAME or Document.FLAG_DIR_SUPPORTS_CREATE)
    }

    override fun onCreate() = true

    override fun queryRoots(projection: Array<out String>?): Cursor =
        MatrixCursor(arrayOf(Root.COLUMN_ROOT_ID, Root.COLUMN_DOCUMENT_ID, Root.COLUMN_TITLE, Root.COLUMN_FLAGS)).apply {
            addRow(arrayOf<Any>("root", "root", "Logs", Root.FLAG_SUPPORTS_CREATE or Root.FLAG_SUPPORTS_IS_CHILD))
        }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        guard()
        // As Android's own provider: a document that's gone is FileNotFoundException, which
        // DocumentsProvider.query answers with no cursor.
        val file = fileOf(documentId).takeIf { it.exists() } ?: throw java.io.FileNotFoundException(documentId)
        return MatrixCursor(projection ?: docColumns).apply { row(this, file) }
    }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor {
        guard()
        return MatrixCursor(projection ?: docColumns).apply { fileOf(parentDocumentId).listFiles()?.sortedBy { it.name }?.forEach { row(this, it) } }
    }

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        guard()
        val flags = ParcelFileDescriptor.parseMode(mode)
        if (failWrites && 'w' in mode) {
            if (flags and ParcelFileDescriptor.MODE_TRUNCATE != 0) java.io.FileOutputStream(fileOf(documentId)).close()
            throw java.io.FileNotFoundException("no space left")
        }
        return ParcelFileDescriptor.open(fileOf(documentId), flags)
    }

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        guard()
        val f = unique(fileOf(parentDocumentId), displayName)
        if (mimeType == Document.MIME_TYPE_DIR) f.mkdirs() else f.createNewFile()
        return idOf(f)
    }

    override fun renameDocument(documentId: String, displayName: String): String {
        guard()
        val f = fileOf(documentId)
        val to = unique(f.parentFile!!, displayName)
        check(f.renameTo(to)) { "rename failed" }
        return idOf(to)
    }

    /**
     * [name] in [parent], or with " (1)" and so on added where it's taken, as Android's own
     * provider picks a name. Shared storage doesn't tell capitals apart, so neither does this,
     * and a document renamed to its own name in other capitals counts as taken.
     */
    private fun unique(parent: File, name: String): File {
        val dot = name.lastIndexOf('.')
        val (base, ext) = if (dot > 0) name.substring(0, dot) to name.substring(dot) else name to ""
        val taken = parent.list().orEmpty()
        var candidate = name
        var n = 0
        while (taken.any { it.equals(candidate, ignoreCase = true) }) candidate = "$base (${++n})$ext"
        return File(parent, candidate)
    }

    override fun deleteDocument(documentId: String) {
        guard()
        fileOf(documentId).deleteRecursively()
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String) =
        parentDocumentId == "root" || documentId.startsWith("$parentDocumentId/")
}
