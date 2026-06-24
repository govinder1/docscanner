package com.govi.docscanner.data

import android.content.Context
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

class DocumentRepository(private val documentDao: DocumentDao, private val context: Context) {

    val allDocuments: Flow<List<Document>> = documentDao.getAllDocuments().map { it ?: emptyList() }
    val favoriteDocuments: Flow<List<Document>> = documentDao.getFavoriteDocuments().map { it ?: emptyList() }
    
    fun searchDocuments(query: String): Flow<List<Document>> = 
        documentDao.searchDocuments(query).map { it ?: emptyList() }

    suspend fun updateDocument(document: Document) = documentDao.updateDocument(document)
    suspend fun clearCache() = documentDao.clearAll()

    suspend fun insertCapturedDocument(document: Document) {
        documentDao.insertDocuments(listOf(document))
    }

    suspend fun scanStorage(): Int = withContext(Dispatchers.IO) {
        // Get existing documents to preserve state (like isFavorite)
        val existingDocs = documentDao.getAllDocumentsList().associateBy { it.path }
        val scannedDocsFromMediaStore = mutableListOf<Document>()
        var newFilesCount = 0
        
        val projection = arrayOf(
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.MIME_TYPE
        )

        // MIME types for the requested document formats including JPEG/PNG for scanned images
        val mimeTypes = listOf(
            "text/plain", "application/rtf", "text/rtf",
            "application/pdf",
            "image/jpeg", "image/png",
            "application/msword", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.oasis.opendocument.text",
            "application/vnd.ms-excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.oasis.opendocument.spreadsheet",
            "application/vnd.ms-powerpoint", "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/vnd.oasis.opendocument.presentation"
        )

        val selection = MediaStore.Files.FileColumns.MIME_TYPE + " IN (" + mimeTypes.joinToString(",") { "'$it'" } + ")"
        val queryUri = MediaStore.Files.getContentUri("external")

        context.contentResolver.query(
            queryUri,
            projection,
            selection,
            null,
            null
        )?.use { cursor ->
            val dataColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATA)
            val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
            val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
            val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)
            val mimeColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)

            while (cursor.moveToNext()) {
                val path = cursor.getString(dataColumn) ?: continue
                val name = cursor.getString(nameColumn)
                val size = cursor.getLong(sizeColumn)
                val lastModified = cursor.getLong(dateColumn) * 1000
                val mimeType = cursor.getString(mimeColumn)
                
                val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: ""
                
                val category = when (mimeType) {
                    "application/pdf" -> "PDF"
                    "image/jpeg", "image/png" -> "All Docs"
                    "text/plain", "application/rtf", "text/rtf" -> "Text & Notes"
                    "application/msword", 
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document", 
                    "application/vnd.oasis.opendocument.text" -> "Word"
                    "application/vnd.ms-excel", 
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", 
                    "application/vnd.oasis.opendocument.spreadsheet" -> "Spreadsheets"
                    "application/vnd.ms-powerpoint", 
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation", 
                    "application/vnd.oasis.opendocument.presentation" -> "PPT"
                    else -> "All Docs"
                }

                if (File(path).exists()) {
                    val existingDoc = existingDocs[path]
                    if (existingDoc == null) {
                        newFilesCount++
                    }
                    scannedDocsFromMediaStore.add(Document(
                        path = path,
                        name = name ?: File(path).name,
                        extension = extension,
                        size = size,
                        lastModified = lastModified,
                        isFavorite = existingDoc?.isFavorite ?: false, // Preserve favorite state
                        category = category
                    ))
                }
            }
        }
        
        // 1. Update database with all files currently found in storage
        documentDao.insertDocuments(scannedDocsFromMediaStore)
        
        // 2. Cleanup: Only remove documents from DB if the actual file no longer exists on disk.
        // This ensures that manually added documents (from insertCapturedDocument) are not 
        // removed just because MediaStore hasn't indexed them yet, as long as they exist on disk.
        val currentAllPathsInDb = documentDao.getAllPaths()
        val pathsToRemove = currentAllPathsInDb.filter { path ->
            !File(path).exists()
        }
        
        if (pathsToRemove.isNotEmpty()) {
            documentDao.deleteDocumentsByPath(pathsToRemove)
        }

        newFilesCount
    }
}
