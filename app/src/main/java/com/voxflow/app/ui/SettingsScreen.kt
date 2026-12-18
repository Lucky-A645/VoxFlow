package com.voxflow.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.voxflow.app.ui.theme.*

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    uiState: UiState
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        // API Key Section
        Text(
            text = "API Key",
            style = MaterialTheme.typography.labelLarge,
            color = White,
            modifier = Modifier.padding(vertical = 12.dp)
        )

        GlassSurface(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 12.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OledTextField(
                    value = uiState.apiKey,
                    onValueChange = { viewModel.saveApiKey(it) },
                    placeholder = "Enter new Groq API Key",
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ActionButton(
                        text = if (uiState.apiKeyValidated) "Update Key" else "Validate Key",
                        onClick = { viewModel.saveApiKey(uiState.apiKey) },
                        enabled = uiState.apiKey.isNotBlank() && !uiState.isLoading
                    )
                    if (uiState.apiKeyValidated) {
                        ActionButton(
                            text = "Delete Key",
                            onClick = { viewModel.deleteApiKey() },
                            variant = ButtonVariant.DESTRUCTIVE
                        )
                    }
                }

                if (uiState.apiKeyValidated) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ModelBadge(modelName = uiState.primaryModel)
                        ModelBadge(modelName = uiState.fallbackModel)
                        ModelBadge(modelName = uiState.cleanupModel)
                    }
                }

                uiState.errorMessage?.let { error ->
                    Text(
                        text = error,
                        style = MaterialTheme.typography.labelSmall,
                        color = Error
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Language Mode
        Text(
            text = "Language Mode",
            style = MaterialTheme.typography.labelLarge,
            color = White
        )

        GlassSurface(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 12.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LanguageSelector(
                    selectedLanguage = uiState.languageMode,
                    onLanguageSelected = { viewModel.setLanguageMode(it) }
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // AI Cleanup Toggle
        Text(
            text = "AI Cleanup",
            style = MaterialTheme.typography.labelLarge,
            color = White
        )

        GlassSurface(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 12.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OledSwitch(
                    checked = uiState.cleanupEnabled,
                    onCheckedChange = { viewModel.setCleanupEnabled(it) },
                    label = "Enable AI Cleanup (Llama 3.1 8B)"
                )

                Text(
                    text = "Removes filler words, fixes punctuation. Auto-bypasses for short clean phrases.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Gray600
                )

                OledTextField(
                    value = uiState.customVocab,
                    onValueChange = { viewModel.setCustomVocab(it) },
                    placeholder = "Custom vocabulary (comma-separated)",
                    singleLine = true
                )

                OledSwitch(
                    checked = uiState.appToneEnabled,
                    onCheckedChange = { viewModel.setAppToneEnabled(it) },
                    label = "App-Aware Tone"
                )

                Text(
                    text = "Auto-adapts tone for messaging, email, notes, and code editors.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Gray600
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Pending Audio Queue
        Text(
            text = "Pending Audio Queue (${uiState.pendingAudioCount} / 10, ${uiState.pendingAudioSize / 1024} KB)",
            style = MaterialTheme.typography.labelLarge,
            color = White
        )

        if (uiState.pendingAudios.isEmpty()) {
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 12.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .height(100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No pending audio clips",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Gray600
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxHeight = 300.dp
            ) {
                items(uiState.pendingAudios, key = { it.id }) { audio ->
                    PendingAudioItem(
                        audio = audio,
                        onRetry = { viewModel.retryPendingAudio(audio) },
                        onDelete = { viewModel.deletePendingAudio(audio.id) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Clear buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ActionButton(
                text = "Clear Pending Audio",
                onClick = { viewModel.clearPendingAudios() },
                variant = ButtonVariant.SECONDARY
            )
            ActionButton(
                text = "Clear History",
                onClick = { viewModel.clearHistory() },
                variant = ButtonVariant.DESTRUCTIVE
            )
        }

        Spacer(modifier = Modifier.height(40.dp))
    }
}