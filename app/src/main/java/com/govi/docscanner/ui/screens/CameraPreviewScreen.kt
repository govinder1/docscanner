package com.govi.docscanner.ui.screens

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.govi.docscanner.ui.DocumentViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraPreviewScreen(
    viewModel: DocumentViewModel,
    onNavigateBack: () -> Unit,
    onSaveComplete: () -> Unit
) {
    val capturedBitmap by viewModel.capturedBitmap.collectAsState()
    var currentBitmap by remember(capturedBitmap) { mutableStateOf(capturedBitmap) }
    var showFormatDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Preview Scan") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.Close, contentDescription = "Cancel")
                    }
                }
            )
        },
        bottomBar = {
            BottomAppBar {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    IconButton(onClick = {
                        currentBitmap?.let {
                            val matrix = Matrix().apply { postRotate(90f) }
                            currentBitmap = Bitmap.createBitmap(it, 0, 0, it.width, it.height, matrix, true)
                        }
                    }) {
                        Icon(Icons.Default.RotateRight, contentDescription = "Rotate")
                    }

                    Button(onClick = { showFormatDialog = true }) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Save")
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            currentBitmap?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            } ?: Text("No image captured")
        }
    }

    if (showFormatDialog) {
        AlertDialog(
            onDismissRequest = { showFormatDialog = false },
            title = { Text("Save As") },
            text = { Text("Choose the format for your scanned document.") },
            confirmButton = {
                TextButton(onClick = {
                    currentBitmap?.let {
                        viewModel.saveScannedDocument(it, "PDF", onSaveComplete)
                    }
                    showFormatDialog = false
                }) {
                    Text("PDF")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    currentBitmap?.let {
                        viewModel.saveScannedDocument(it, "JPG", onSaveComplete)
                    }
                    showFormatDialog = false
                }) {
                    Text("JPG")
                }
            }
        )
    }
}
