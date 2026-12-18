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
fun HomeScreen(
    viewModel: MainViewModel,
    uiState: UiState,
    onRequestMicPermission: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestAccessibilityPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(searchQuery) {
        viewModel.refreshHistory(searchQuery)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // Permission Status Pills
        Text(
            text = "Status",
            style = MaterialTheme.typography.labelLarge,
            color = White,
            modifier = Modifier.padding(vertical = 12.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PermissionPill(
                label = "Mic",
                isGranted = uiState.micPermissionGranted,
                onClick = onRequestMicPermission
            )
            PermissionPill(
                label = "Accessibility",
                isGranted = uiState.accessibilityServiceEnabled,
                onClick = onRequestAccessibilityPermission
            )
            PermissionPill(
                label = "Overlay",
                isGranted = uiState.overlayPermissionGranted,
                onClick = onRequestOverlayPermission
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Live Test Box
        Text(
            text = "Live Test",
            style = MaterialTheme.typography.labelLarge,
            color = White
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Tap the bubble above your keyboard to test voice-to-text",
            style = MaterialTheme.typography.bodySmall,
            color = Gray900
        )

        Spacer(modifier = Modifier.height(12.dp))

        var testText by remember { mutableStateOf("") }
        OledTextField(
            value = testText,
            onValueChange = { testText = it },
            placeholder = "Test your voice here...",
            singleLine = false,
            modifier = Modifier.height(100.dp)
        )

        Spacer(modifier = Modifier.height(24.dp))

        // History Search
        Text(
            text = "History",
            style = MaterialTheme.typography.labelLarge,
            color = White
        )

        Spacer(modifier = Modifier.height(8.dp))

        OledTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = "Search history..."
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (uiState.historyEntries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No history yet. Start speaking!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Gray600
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(uiState.historyEntries, key = { it.id }) { entry ->
                    HistoryCard(
                        entry = entry,
                        onCopy = { viewModel.copyToClipboard(entry.cleanText) },
                        onDelete = { viewModel.deleteHistoryEntry(entry.id) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(40.dp))
    }
}