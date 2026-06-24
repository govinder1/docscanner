package com.govi.docscanner.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents ORDER BY lastModified DESC")
    fun getAllDocuments(): Flow<List<Document>?>

    @Query("SELECT * FROM documents")
    suspend fun getAllDocumentsList(): List<Document>

    @Query("SELECT path FROM documents")
    suspend fun getAllPaths(): List<String>

    @Query("SELECT * FROM documents WHERE isFavorite = 1 ORDER BY lastModified DESC")
    fun getFavoriteDocuments(): Flow<List<Document>?>

    @Query("SELECT * FROM documents WHERE name LIKE '%' || :searchQuery || '%' ORDER BY lastModified DESC")
    fun searchDocuments(searchQuery: String): Flow<List<Document>?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocuments(documents: List<Document>)

    @Update
    suspend fun updateDocument(document: Document)

    @Query("DELETE FROM documents")
    suspend fun clearAll()

    @Query("DELETE FROM documents WHERE path IN (:paths)")
    suspend fun deleteDocumentsByPath(paths: List<String>)
}
