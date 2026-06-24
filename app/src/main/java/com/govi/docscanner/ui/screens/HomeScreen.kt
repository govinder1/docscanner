package com.govi.docscanner.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshContainer
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.govi.docscanner.data.Document
import com.govi.docscanner.ui.DocumentViewModel
import com.govi.docscanner.ui.components.BottomNavigationBar
import com.govi.docscanner.ui.components.DocumentItemCard
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: DocumentViewModel,
    onNavigateToFavorites: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onOpenFile: (File) -> Unit,
    onShareFile: (File) -> Unit,
    onRequestPermission: (String, (Boolean) -> Unit) -> Unit,
    onLaunchCamera: () -> Unit
) {
    val documents by viewModel.allDocuments.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val context = LocalContext.current
    
    var selectedTab by remember { mutableStateOf("All Docs") }
    val tabs = listOf("All Docs", "PDF", "Text & Notes", "Word", "Spreadsheets", "PPT")

    val filteredDocuments = remember(documents, selectedTab) {
        if (selectedTab == "All Docs") documents
        else documents.filter { it.category == selectedTab }
    }

    // Pagination state
    var currentPage by remember { mutableIntStateOf(1) }
    val pageSize = 10
    val totalPages = remember(filteredDocuments) {
        if (filteredDocuments.isEmpty()) 1 else (filteredDocuments.size + pageSize - 1) / pageSize
    }
    val pagedDocuments = remember(filteredDocuments, currentPage) {
        val startIndex = (currentPage - 1) * pageSize
        filteredDocuments.drop(startIndex).take(pageSize)
    }

    // Reset page on filter change
    LaunchedEffect(selectedTab, searchQuery) {
        currentPage = 1
    }

    // Pull to Refresh state
    val pullToRefreshState = rememberPullToRefreshState()
    if (pullToRefreshState.isRefreshing) {
        LaunchedEffect(true) {
            viewModel.scanDocuments()
        }
    }
    LaunchedEffect(isScanning) {
        if (!isScanning) {
            pullToRefreshState.endRefresh()
        }
    }

    // Collect scan result events
    LaunchedEffect(Unit) {
        viewModel.scanResultEvent.collect { message ->
            // Filter out cache-related messages as they should appear on the Settings screen
            if (!message.contains("cache", ignoreCase = true)) {
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(pullToRefreshState.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text("DocScanner") },
                actions = {
                    IconButton(
                        onClick = { if (!isBusy) onLaunchCamera() },
                        enabled = !isBusy
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = "Scan with Camera")
                    }
                    IconButton(
                        onClick = { viewModel.scanDocuments() },
                        enabled = !isBusy
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Rescan")
                    }
                }
            )
        },
        bottomBar = {
            BottomNavigationBar(
                currentRoute = "home",
                onNavigateHome = {},
                onNavigateFavorites = onNavigateToFavorites,
                onNavigateSettings = onNavigateToSettings
            )
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                SearchBar(
                    query = searchQuery,
                    onQueryChange = { viewModel.onSearchQueryChange(it) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    placeholder = { Text("Search documents") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    active = false,
                    onActiveChange = {},
                    onSearch = {}
                ) { }

                ScrollableTabRow(
                    selectedTabIndex = tabs.indexOf(selectedTab),
                    edgePadding = 16.dp,
                    divider = {},
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                ) {
                    tabs.forEach { tab ->
                        Tab(
                            selected = selectedTab == tab,
                            onClick = { if (!isBusy) selectedTab = tab },
                            text = { Text(tab) }
                        )
                    }
                }

                if (filteredDocuments.isEmpty() && !isScanning) {
                    EmptyState(
                        onScan = onLaunchCamera,
                        onRescan = { 
                            onRequestPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) { granted ->
                                if (granted) viewModel.scanDocuments()
                            }
                        }
                    )
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(modifier = Modifier.weight(1f)) {
                            items(pagedDocuments) { doc ->
                                DocumentItemCard(
                                    document = doc,
                                    onFavoriteToggle = { viewModel.toggleFavorite(doc) },
                                    onOpen = { if (!isBusy) onOpenFile(File(doc.path)) },
                                    onShare = { if (!isBusy) onShareFile(File(doc.path)) }
                                )
                            }
                        }

                        // Pagination Controls (Common for all types)
                        if (filteredDocuments.size > pageSize) {
                            PaginationControls(
                                currentPage = currentPage,
                                totalPages = totalPages,
                                onPageChange = { currentPage = it },
                                isEnabled = !isBusy
                            )
                        }
                    }
                }
            }

            PullToRefreshContainer(
                state = pullToRefreshState,
                modifier = Modifier.align(Alignment.TopCenter)
            )
            
            if (isScanning && !pullToRefreshState.isRefreshing) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter)
                )
            }
        }
    }
}

@Composable
fun PaginationControls(
    currentPage: Int,
    totalPages: Int,
    onPageChange: (Int) -> Unit,
    isEnabled: Boolean
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        tonalElevation = 3.dp,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = { onPageChange(currentPage - 1) },
                enabled = isEnabled && currentPage > 1
            ) {
                Icon(Icons.Default.ChevronLeft, contentDescription = null)
                Text("Previous")
            }
            
            Text(
                text = "Page $currentPage of $totalPages",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            
            TextButton(
                onClick = { onPageChange(currentPage + 1) },
                enabled = isEnabled && currentPage < totalPages
            ) {
                Text("Next")
                Icon(Icons.Default.ChevronRight, contentDescription = null)
            }
        }
    }
}

@Composable
fun EmptyState(onScan: () -> Unit, onRescan: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "No documents found",
            style = MaterialTheme.typography.headlineSmall
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Your scanned files, receipts, and notes will be securely stored here.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onScan,
            modifier = Modifier.fillMaxWidth(0.7f)
        ) {
            Icon(Icons.Default.CameraAlt, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Scan Documents")
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onRescan,
            modifier = Modifier.fillMaxWidth(0.7f)
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Rescan")
        }
    }
}
