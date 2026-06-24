package com.govi.docscanner.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import android.media.MediaScannerConnection
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.govi.docscanner.data.AppDatabase
import com.govi.docscanner.data.Document
import com.govi.docscanner.data.DocumentRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

class DocumentViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: DocumentRepository
    
    val allDocuments: StateFlow<List<Document>>
    val favoriteDocuments: StateFlow<List<Document>>
    
    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy = _isBusy.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning = _isScanning.asStateFlow()

    private val _capturedBitmap = MutableStateFlow<Bitmap?>(null)
    val capturedBitmap = _capturedBitmap.asStateFlow()

    // SharedFlow for UI messages (Toasts) to allow multiple collectors (Home and Settings)
    private val _scanResultEvent = MutableSharedFlow<String>()
    val scanResultEvent = _scanResultEvent.asSharedFlow()

    init {
        val database = AppDatabase.getDatabase(application)
        repository = DocumentRepository(database.documentDao(), application)
        
        allDocuments = _searchQuery
            .debounce(300)
            .flatMapLatest { query ->
                if (query.isEmpty()) repository.allDocuments
                else repository.searchDocuments(query)
            }
            .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
            
        favoriteDocuments = repository.favoriteDocuments
            .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun toggleFavorite(document: Document) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.updateDocument(document.copy(isFavorite = !document.isFavorite))
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun scanDocuments() {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            try {
                val newFilesCount = repository.scanStorage()
                if (newFilesCount > 0) {
                    _scanResultEvent.emit("$newFilesCount new files found")
                } else {
                    _scanResultEvent.emit("No new file found")
                }
            } catch (e: Exception) {
                e.printStackTrace()
                _scanResultEvent.emit("Scan failed")
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun clearCache() {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.clearCache()
                _scanResultEvent.emit("Cache cleared successfully")
            } catch (e: Exception) {
                e.printStackTrace()
                _scanResultEvent.emit("Failed to clear cache")
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun setCapturedBitmap(bitmap: Bitmap?) {
        _capturedBitmap.value = bitmap
    }

    fun saveScannedDocument(bitmap: Bitmap, format: String, onComplete: () -> Unit) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val currentTime = System.currentTimeMillis()
                val timeStamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(currentTime))
                val extension = if (format == "PDF") "pdf" else "jpg"
                val fileName = "Scan_$timeStamp.$extension"

                // Save to public Documents folder to ensure it persists and is visible to MediaStore
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileName)

                FileOutputStream(file).use { out ->
                    if (format == "PDF") {
                        val pdfDocument = PdfDocument()
                        val pageInfo = PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, 1).create()
                        val page = pdfDocument.startPage(pageInfo)
                        page.canvas.drawBitmap(bitmap, 0f, 0f, null)
                        pdfDocument.finishPage(page)
                        pdfDocument.writeTo(out)
                        pdfDocument.close()
                    } else {
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                    }
                }

                // Notify MediaScanner so the system indexes the new file
                MediaScannerConnection.scanFile(
                    getApplication(),
                    arrayOf(file.absolutePath),
                    arrayOf(if (format == "PDF") "application/pdf" else "image/jpeg"),
                    null
                )

                repository.insertCapturedDocument(Document(
                    path = file.absolutePath,
                    name = file.name,
                    extension = extension,
                    size = file.length(),
                    lastModified = currentTime, // Explicitly use current time for immediate sorting
                    isFavorite = false,
                    category = if (format == "PDF") "PDF" else "All Docs"
                ))
                
                _scanResultEvent.emit("Document saved successfully")
            } catch (e: Exception) {
                e.printStackTrace()
                _scanResultEvent.emit("Failed to save document")
            } finally {
                _isBusy.value = false
                onComplete()
            }
        }
    }
}
