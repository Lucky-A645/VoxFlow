package com.voxflow.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voxflow.app.VoxFlowApp
import com.voxflow.app.ui.theme.*

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: MainViewModel

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.checkPermissions()
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.checkPermissions()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as VoxFlowApp
        viewModel = ViewModelProvider(this, ViewModelFactory(app))[MainViewModel::class.java]

        setContent {
            OledTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (!uiState.isOnboardingComplete) {
                            OnboardingScreen(
                                viewModel = viewModel,
                                onComplete = { viewModel.completeOnboarding() }
                            )
                        } else {
                            // Tab navigation
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                TabButton(
                                    text = "Home",
                                    isSelected = uiState.currentTab == Tab.HOME,
                                    onClick = { viewModel.setCurrentTab(Tab.HOME) },
                                    modifier = Modifier.weight(1f)
                                )
                                TabButton(
                                    text = "Settings",
                                    isSelected = uiState.currentTab == Tab.SETTINGS,
                                    onClick = { viewModel.setCurrentTab(Tab.SETTINGS) },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            when (uiState.currentTab) {
                                Tab.HOME -> HomeScreen(
                                    viewModel = viewModel,
                                    uiState = uiState,
                                    onRequestMicPermission = { requestMicPermission() },
                                    onRequestOverlayPermission = { viewModel.openOverlaySettings() },
                                    onRequestAccessibilityPermission = { viewModel.openAccessibilitySettings() },
                                    onRequestNotificationPermission = { requestNotificationPermission() }
                                )
                                Tab.SETTINGS -> SettingsScreen(
                                    viewModel = viewModel,
                                    uiState = uiState
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun requestMicPermission() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.checkPermissions()
        viewModel.refreshPendingAudios()
        viewModel.refreshHistory()
    }
}

// Simple ViewModel Factory
class ViewModelFactory(private val app: VoxFlowApp) : ViewModelProvider.Factory {
    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return MainViewModel(app) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}