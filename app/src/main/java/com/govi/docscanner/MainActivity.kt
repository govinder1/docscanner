package com.govi.docscanner

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.govi.docscanner.ui.DocumentViewModel
import com.govi.docscanner.ui.screens.*
import com.govi.docscanner.ui.theme.DocscannerTheme
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

class MainActivity : ComponentActivity() {

    private var onPermissionResult: ((Boolean) -> Unit)? = null
    private var photoUri: Uri? = null
    private val _navigateToCameraPreview = MutableStateFlow(false)

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        onPermissionResult?.invoke(isGranted)
    }

    private val manageStorageLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            onPermissionResult?.invoke(Environment.isExternalStorageManager())
        }
    }

    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            _navigateToCameraPreview.value = true
        } else {
            Toast.makeText(this, "Capture failed", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DocscannerTheme {
                val navController = rememberNavController()
                val viewModel: DocumentViewModel = viewModel()
                val context = LocalContext.current
                
                // Double back to exit logic
                val currentBackStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = currentBackStackEntry?.destination?.route
                var lastBackPressTime by remember { mutableLongStateOf(0L) }

                BackHandler(enabled = true) {
                    if (currentRoute == "home" || currentRoute == "splash") {
                        val currentTime = System.currentTimeMillis()
                        if (currentTime - lastBackPressTime < 2000) {
                            finish()
                        } else {
                            lastBackPressTime = currentTime
                            Toast.makeText(context, "Press back again to exit", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        navController.popBackStack()
                    }
                }

                // Handle navigation to preview after capture
                val triggerPreview by _navigateToCameraPreview.collectAsState()
                LaunchedEffect(triggerPreview) {
                    if (triggerPreview) {
                        photoUri?.let { uri ->
                            try {
                                val bitmap = contentResolver.openInputStream(uri)?.use {
                                    BitmapFactory.decodeStream(it)
                                }
                                if (bitmap != null) {
                                    viewModel.setCapturedBitmap(bitmap)
                                    navController.navigate("cameraPreview")
                                } else {
                                    Toast.makeText(this@MainActivity, "Failed to load image", Toast.LENGTH_SHORT).show()
                                }
                            } catch (e: Exception) {
                                Toast.makeText(this@MainActivity, "Error processing image", Toast.LENGTH_SHORT).show()
                            }
                        }
                        _navigateToCameraPreview.value = false
                    }
                }

                NavHost(navController = navController, startDestination = "splash") {
                    composable("splash") {
                        SplashScreen(onSplashFinished = {
                            checkAndRequestStoragePermission { granted ->
                                if (granted) {
                                    viewModel.scanDocuments()
                                    navController.navigate("home") {
                                        popUpTo("splash") { inclusive = true }
                                    }
                                } else {
                                    Toast.makeText(this@MainActivity, "Storage permission is required to use this app.", Toast.LENGTH_LONG).show()
                                    finish()
                                }
                            }
                        })
                    }
                    composable("home") {
                        HomeScreen(
                            viewModel = viewModel,
                            onNavigateToFavorites = {
                                navController.navigate("favorites") {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onNavigateToSettings = {
                                navController.navigate("settings") {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenFile = { file -> openFile(file) },
                            onShareFile = { file -> shareFile(file) },
                            onRequestPermission = { permission, onResult ->
                                checkAndRequestPermissions(permission, onResult)
                            },
                            onLaunchCamera = {
                                checkAndRequestPermissions(Manifest.permission.CAMERA) { granted ->
                                    if (granted) {
                                        launchCamera()
                                    } else {
                                        Toast.makeText(this@MainActivity, "Camera access required to scan documents.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        )
                    }
                    composable("cameraPreview") {
                        CameraPreviewScreen(
                            viewModel = viewModel,
                            onNavigateBack = { navController.popBackStack() },
                            onSaveComplete = {
                                navController.popBackStack("home", false)
                            }
                        )
                    }
                    composable("favorites") {
                        FavoritesScreen(
                            viewModel = viewModel,
                            onNavigateToHome = {
                                navController.navigate("home") {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onNavigateToSettings = {
                                navController.navigate("settings") {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenFile = { file -> openFile(file) },
                            onShareFile = { file -> shareFile(file) }
                        )
                    }
                    composable("settings") {
                        SettingsScreen(
                            viewModel = viewModel,
                            onNavigateToHome = {
                                navController.navigate("home") {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onNavigateToFavorites = {
                                navController.navigate("favorites") {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onRequestPermission = { permission, onResult ->
                                checkAndRequestPermissions(permission, onResult)
                            }
                        )
                    }
                }
            }
        }
    }

    private fun launchCamera() {
        try {
            val photoFile = File.createTempFile("IMG_", ".jpg", getExternalFilesDir(Environment.DIRECTORY_PICTURES))
            photoUri = FileProvider.getUriForFile(this, "$packageName.provider", photoFile)
            takePictureLauncher.launch(photoUri!!)
        } catch (e: Exception) {
            Toast.makeText(this, "Failed to create temp file", Toast.LENGTH_SHORT).show()
        }
    }

    private fun checkAndRequestStoragePermission(onResult: (Boolean) -> Unit) {
        onPermissionResult = onResult
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (Environment.isExternalStorageManager()) {
                onResult(true)
            } else {
                try {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                    intent.data = Uri.parse("package:$packageName")
                    manageStorageLauncher.launch(intent)
                } catch (e: Exception) {
                    val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                    manageStorageLauncher.launch(intent)
                }
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
                onResult(true)
            } else {
                requestPermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
    }

    private fun checkAndRequestPermissions(permission: String, onResult: (Boolean) -> Unit) {
        onPermissionResult = onResult
        
        if (permission == Manifest.permission.READ_EXTERNAL_STORAGE && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            checkAndRequestStoragePermission(onResult)
            return
        }

        if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) {
            onResult(true)
        } else {
            requestPermissionLauncher.launch(permission)
        }
    }

    private fun openFile(file: File) {
        if (!file.exists()) {
            Toast.makeText(this, "File deleted or moved", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.provider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, getMimeType(file))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_WHEN_TASK_RESET)
            }
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Unable to open file: No app found", Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareFile(file: File) {
        if (!file.exists()) {
            Toast.makeText(this, "File deleted or moved", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.provider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = getMimeType(file)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Share Document"))
        } catch (e: Exception) {
            Toast.makeText(this, "Unable to share file", Toast.LENGTH_SHORT).show()
        }
    }

    private fun getMimeType(file: File): String {
        return when (file.extension.lowercase()) {
            "pdf" -> "application/pdf"
            "doc", "docx" -> "application/msword"
            "xls", "xlsx" -> "application/vnd.ms-excel"
            "txt" -> "text/plain"
            "rtf" -> "application/rtf"
            "odt" -> "application/vnd.oasis.opendocument.text"
            "ods" -> "application/vnd.oasis.opendocument.spreadsheet"
            "ppt", "pptx" -> "application/vnd.ms-powerpoint"
            "odp" -> "application/vnd.oasis.opendocument.presentation"
            "eml" -> "message/rfc822"
            "msg" -> "application/vnd.ms-outlook"
            "zip" -> "application/zip"
            "rar" -> "application/x-rar-compressed"
            else -> "*/*"
        }
    }
}
