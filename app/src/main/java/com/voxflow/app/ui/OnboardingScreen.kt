package com.voxflow.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voxflow.app.R
import com.voxflow.app.ui.theme.*

@Composable
fun OnboardingScreen(
    viewModel: MainViewModel,
    onComplete: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var apiKey by remember { mutableStateOf("") }
    var showPermissions by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(60.dp))

        // VoxFlow Logo
        Image(
            painter = painterResource(id = R.drawable.ic_voxflow_logo),
            contentDescription = "VoxFlow Logo",
            modifier = Modifier.size(80.dp)
        )

        Spacer(modifier = Modifier.height(32.dp))

        Text(
            text = "Welcome to VoxFlow",
            style = MaterialTheme.typography.headlineLarge,
            color = White
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Voice-to-Text with AI-powered cleanup for Hinglish & English",
            style = MaterialTheme.typography.bodyMedium,
            color = Gray900,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(48.dp))

        if (!showPermissions) {
            // API Key Input
            Text(
                text = "Paste your Groq API Key",
                style = MaterialTheme.typography.labelLarge,
                color = White
            )

            Spacer(modifier = Modifier.height(12.dp))

            OledTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                placeholder = "gsk_...",
                singleLine = true
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Your key is encrypted and stored locally on your device",
                style = MaterialTheme.typography.labelSmall,
                color = Gray600,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(24.dp))

            ActionButton(
                text = if (uiState.isLoading) "Validating..." else "Validate & Continue",
                onClick = { viewModel.saveApiKey(apiKey) },
                enabled = apiKey.isNotBlank() && !uiState.isLoading
            )

            uiState.errorMessage?.let { error ->
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = error,
                    style = MaterialTheme.typography.labelSmall,
                    color = Error,
                    textAlign = TextAlign.Center
                )
            }

            if (uiState.apiKeyValidated) {
                Spacer(modifier = Modifier.height(24.dp))
                ActionButton(
                    text = "Next: Setup Permissions",
                    onClick = { showPermissions = true }
                )
            }
        } else {
            // Permissions Checklist
            Text(
                text = "Quick Setup",
                style = MaterialTheme.typography.headlineSmall,
                color = White
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Grant these permissions to enable the floating bubble",
                style = MaterialTheme.typography.bodyMedium,
                color = Gray900,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(32.dp))

            // Permission pills
            PermissionPill(
                label = "Microphone",
                isGranted = uiState.micPermissionGranted,
                onClick = { viewModel.openMicSettings() }
            )

            Spacer(modifier = Modifier.height(12.dp))

            PermissionPill(
                label = "Accessibility Service",
                isGranted = uiState.accessibilityServiceEnabled,
                onClick = { viewModel.openAccessibilitySettings() }
            )

            Spacer(modifier = Modifier.height(12.dp))

            PermissionPill(
                label = "Overlay (Draw over apps)",
                isGranted = uiState.overlayPermissionGranted,
                onClick = { viewModel.openOverlaySettings() }
            )

            Spacer(modifier = Modifier.height(12.dp))

            PermissionPill(
                label = "Notifications",
                isGranted = uiState.notificationPermissionGranted,
                onClick = { viewModel.openNotificationSettings() }
            )

            Spacer(modifier = Modifier.height(48.dp))

            ActionButton(
                text = "Enter VoxFlow",
                onClick = onComplete
            )

            Spacer(modifier = Modifier.height(16.dp))

            TextButton(
                onClick = { viewModel.checkPermissions() },
                colors = ButtonDefaults.textButtonColors(contentColor = Gray600)
            ) {
                Text("Refresh Permissions", style = MaterialTheme.typography.labelMedium)
            }
        }

        Spacer(modifier = Modifier.height(40.dp))
    }
}