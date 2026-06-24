package com.govi.docscanner.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.govi.docscanner.ui.DocumentViewModel
import com.govi.docscanner.ui.components.BottomNavigationBar
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: DocumentViewModel,
    onNavigateToHome: () -> Unit,
    onNavigateToFavorites: () -> Unit,
    onRequestPermission: (String, (Boolean) -> Unit) -> Unit
) {
    var showDeleteDialog by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // Collect result events for Settings-specific actions
    LaunchedEffect(Unit) {
        viewModel.scanResultEvent.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Settings") })
        },
        bottomBar = {
            BottomNavigationBar(
                currentRoute = "settings",
                onNavigateHome = onNavigateToHome,
                onNavigateFavorites = onNavigateToFavorites,
                onNavigateSettings = {}
            )
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Manage your storage and preferences",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Card(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        ListItem(
                            headlineContent = { Text("Clear Cache") },
                            supportingContent = { Text("Deletes local database metadata") },
                            leadingContent = { Icon(Icons.Default.Delete, contentDescription = null) },
                            modifier = Modifier.padding(vertical = 8.dp),
                            trailingContent = {
                                TextButton(
                                    enabled = !isProcessing,
                                    onClick = { 
                                        if (!isProcessing) {
                                            showDeleteDialog = true 
                                        }
                                    },
                                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                ) {
                                    Text("Clear")
                                }
                            }
                        )
                    }
                }
            }
            
            if (isProcessing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { 
                if (!isProcessing) showDeleteDialog = false 
            },
            title = { Text("Clear Cache") },
            text = { Text("Are you sure you want to clear the local database? This won't delete your actual files, only the scanned metadata and favorites.") },
            confirmButton = {
                TextButton(
                    enabled = !isProcessing,
                    onClick = {
                        showDeleteDialog = false
                        isProcessing = true
                        scope.launch {
                            viewModel.clearCache()
                            isProcessing = false
                        }
                    }
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isProcessing,
                    onClick = { showDeleteDialog = false }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
