package com.example

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.example.ui.AppTab
import com.example.ui.MainScreen
import com.example.ui.RecoveryViewModel
import com.example.ui.UiEvent
import com.example.ui.theme.FileRestoreTheme

class MainActivity : ComponentActivity() {

    private val viewModel: RecoveryViewModel by viewModels {
        RecoveryViewModel.Factory(application)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            FileRestoreTheme {
                val snackbarHostState = remember { SnackbarHostState() }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    viewModel.refreshPermissions()
                }

                val addScanFolderLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocumentTree()
                ) { uri: Uri? ->
                    if (uri != null) {
                        viewModel.addFolderTree(uri)
                    }
                }

                val pickExportFolderLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocumentTree()
                ) { uri: Uri? ->
                    if (uri != null) {
                        viewModel.setExportTree(uri)
                    }
                }

                val importVaultLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments()
                ) { uris: List<Uri> ->
                    if (uris.isNotEmpty()) {
                        viewModel.importToVault(uris)
                    }
                }

                val untrashLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartIntentSenderForResult()
                ) { result ->
                    viewModel.onUntrashResult(result.resultCode == Activity.RESULT_OK)
                }

                LaunchedEffect(Unit) {
                    viewModel.events.collect { event ->
                        when (event) {
                            is UiEvent.Message -> {
                                snackbarHostState.showSnackbar(event.text)
                            }
                            is UiEvent.LaunchUntrash -> {
                                try {
                                    val req = IntentSenderRequest.Builder(event.intentSender.intentSender).build()
                                    untrashLauncher.launch(req)
                                } catch (_: Exception) {
                                    viewModel.showMessage("Could not launch system untrash prompt")
                                }
                            }
                            is UiEvent.OpenUri -> {
                                try {
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(event.uri, event.mimeType)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    startActivity(intent)
                                } catch (_: ActivityNotFoundException) {
                                    viewModel.showMessage("No app available to open this file type")
                                } catch (_: Exception) {
                                    viewModel.showMessage("Cannot open this file directly — restore it first")
                                }
                            }
                            UiEvent.NavigateToFiles -> {
                                viewModel.selectTab(AppTab.FILES)
                            }
                        }
                    }
                }

                MainScreen(
                    viewModel = viewModel,
                    snackbarHostState = snackbarHostState,
                    onRequestMediaPermissions = {
                        permissionLauncher.launch(viewModel.requiredMediaPermissions())
                    },
                    onPickScanFolder = {
                        addScanFolderLauncher.launch(null)
                    },
                    onPickExportFolder = {
                        pickExportFolderLauncher.launch(null)
                    },
                    onImportVaultFiles = {
                        importVaultLauncher.launch(arrayOf("*/*"))
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
    }
}
