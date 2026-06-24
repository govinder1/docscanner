package com.govi.docscanner.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.govi.docscanner.ui.DocumentViewModel
import com.govi.docscanner.ui.components.BottomNavigationBar
import com.govi.docscanner.ui.components.DocumentItemCard
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    viewModel: DocumentViewModel,
    onNavigateToHome: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onOpenFile: (File) -> Unit,
    onShareFile: (File) -> Unit
) {
    val favorites by viewModel.favoriteDocuments.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Favorites") }
            )
        },
        bottomBar = {
            BottomNavigationBar(
                currentRoute = "favorites",
                onNavigateHome = onNavigateToHome,
                onNavigateFavorites = {},
                onNavigateSettings = onNavigateToSettings
            )
        }
    ) { padding ->
        if (favorites.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "No favorites yet",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                items(favorites) { doc ->
                    DocumentItemCard(
                        document = doc,
                        onFavoriteToggle = { viewModel.toggleFavorite(doc) },
                        onOpen = { onOpenFile(File(doc.path)) },
                        onShare = { onShareFile(File(doc.path)) }
                    )
                }
            }
        }
    }
}
