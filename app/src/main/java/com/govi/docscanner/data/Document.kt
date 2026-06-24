package com.govi.docscanner.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "documents")
data class Document(
    @PrimaryKey val path: String,
    val name: String,
    val extension: String,
    val size: Long,
    val lastModified: Long,
    val isFavorite: Boolean = false,
    val category: String // PDF, Word, Excel, Text, Invoice, Receipt (Invoices/Receipts inferred from name/path for now)
)
