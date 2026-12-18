package com.voxflow.app.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voxflow.app.VoxFlowApp
import com.voxflow.app.core.*
import com.voxflow.app.network.GroqClient
import com.voxflow.app.network.GroqModels
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class UiState(
    val isOnboardingComplete: Boolean = false,
    val apiKey: String = "",
    val apiKeyValidated: Boolean = false,
    val primaryModel: String = "whisper-large-v3-turbo",
    val fallbackModel: String = "whisper-large-v3",
    val cleanupModel: String = "llama-3.1-8b-instant",
    val languageMode: String = "HINGLISH",
    val cleanupEnabled: Boolean = true,
    val customVocab: String = "",
    val appToneEnabled: Boolean = true,
    val pendingAudioCount: Int = 0,
    val pendingAudioSize: Long = 0L,
    val historyEntries: List<HistoryEntry> = emptyList(),
    val pendingAudios: List<PendingAudio> = emptyList(),
    val micPermissionGranted: Boolean = false,
    val overlayPermissionGranted: Boolean = false,
    val accessibilityServiceEnabled: Boolean = false,
    val notificationPermissionGranted: Boolean = false,
    val currentTab: Tab = Tab.HOME,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

enum class Tab { HOME, SETTINGS }

class MainViewModel(private val app: VoxFlowApp) : ViewModel() {

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val prefsStore = app.getPrefsStore()
    private val pendingAudioStore = app.getPendingAudioStore()
    private val keystoreVault = KeystoreVault(app)
    private val groqClient = GroqClient()
    private val historyDb = HistoryDb(app)

    init {
        loadInitialState()
        refreshPendingAudios()
        refreshHistory()
    }

    private fun loadInitialState() {
        val hasKey = keystoreVault.hasApiKey()
        _uiState.value = _uiState.value.copy(
            isOnboardingComplete = prefsStore.onboardingComplete,
            apiKeyValidated = hasKey,
            languageMode = prefsStore.languageMode,
            cleanupEnabled = prefsStore.cleanupEnabled,
            customVocab = prefsStore.customVocab,
            primaryModel = prefsStore.primaryModel,
            fallbackModel = prefsStore.fallbackModel,
            cleanupModel = prefsStore.cleanupModel,
            appToneEnabled = prefsStore.appToneEnabled
        )
        checkPermissions()
    }

    fun saveApiKey(apiKey: String) {
        _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
        viewModelScope.launch {
            try {
                val success = keystoreVault.saveApiKey(apiKey)
                if (success) {
                    // Validate and discover models
                    val (primary, fallback) = groqClient.validateAndDiscoverModels(apiKey)
                    prefsStore.primaryModel = primary
                    prefsStore.fallbackModel = fallback
                    _uiState.value = _uiState.value.copy(
                        apiKey = apiKey,
                        apiKeyValidated = true,
                        primaryModel = primary,
                        fallbackModel = fallback,
                        isLoading = false
                    )
                } else {
                    _uiState.value = _uiState.value.copy(
                        errorMessage = "Failed to save API key securely",
                        isLoading = false
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = e.message ?: "API key validation failed",
                    isLoading = false
                )
            }
        }
    }

    fun deleteApiKey() {
        keystoreVault.deleteApiKey()
        _uiState.value = _uiState.value.copy(
            apiKey = "",
            apiKeyValidated = false,
            primaryModel = GroqModels.DEFAULT_PRIMARY,
            fallbackModel = GroqModels.DEFAULT_FALLBACK
        )
    }

    fun setLanguageMode(mode: String) {
        prefsStore.languageMode = mode
        _uiState.value = _uiState.value.copy(languageMode = mode)
    }

    fun setCleanupEnabled(enabled: Boolean) {
        prefsStore.cleanupEnabled = enabled
        _uiState.value = _uiState.value.copy(cleanupEnabled = enabled)
    }

    fun setCustomVocab(vocab: String) {
        prefsStore.customVocab = vocab
        _uiState.value = _uiState.value.copy(customVocab = vocab)
    }

    fun setAppToneEnabled(enabled: Boolean) {
        prefsStore.appToneEnabled = enabled
        _uiState.value = _uiState.value.copy(appToneEnabled = enabled)
    }

    fun setCurrentTab(tab: Tab) {
        _uiState.value = _uiState.value.copy(currentTab = tab)
    }

    fun completeOnboarding() {
        prefsStore.onboardingComplete = true
        _uiState.value = _uiState.value.copy(isOnboardingComplete = true)
    }

    fun refreshHistory(query: String = "") {
        historyDb.search(query) { results ->
            _uiState.value = _uiState.value.copy(historyEntries = results)
        }
    }

    fun deleteHistoryEntry(id: Long) {
        historyDb.delete(id) { refreshHistory() }
    }

    fun clearHistory() {
        historyDb.clearAll { refreshHistory() }
    }

    fun refreshPendingAudios() {
        val audios = pendingAudioStore.listPending()
        val totalSize = pendingAudioStore.getTotalSizeBytes()
        _uiState.value = _uiState.value.copy(
            pendingAudios = audios,
            pendingAudioCount = audios.size,
            pendingAudioSize = totalSize
        )
    }

    fun deletePendingAudio(id: String) {
        pendingAudioStore.delete(id)
        refreshPendingAudios()
    }

    fun clearPendingAudios() {
        pendingAudioStore.clearAll()
        refreshPendingAudios()
    }

    fun retryPendingAudio(pending: PendingAudio) {
        // Handled by OverlayController
        val overlayController = app.getOverlayController()
        overlayController.retryPendingAudio(pending)
    }

    fun checkPermissions() {
        val micGranted = app.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val overlayGranted = Settings.canDrawOverlays(app)
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true

        // Check accessibility service enabled
        val accessibilityEnabled = isAccessibilityServiceEnabled()

        _uiState.value = _uiState.value.copy(
            micPermissionGranted = micGranted,
            overlayPermissionGranted = overlayGranted,
            accessibilityServiceEnabled = accessibilityEnabled,
            notificationPermissionGranted = notifGranted
        )
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val enabledServices = Settings.Secure.getString(
            app.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.contains(app.packageName)
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        app.startActivity(intent)
    }

    fun openOverlaySettings() {
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        app.startActivity(intent)
    }

    fun openMicSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = android.net.Uri.fromParts("package", app.packageName, null)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        app.startActivity(intent)
    }

    fun openNotificationSettings() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, app.packageName)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = android.net.Uri.fromParts("package", app.packageName, null)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        }
        app.startActivity(intent)
    }

    fun copyToClipboard(text: String) {
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("VoxFlow", text))
    }

    override fun onCleared() {
        super.onCleared()
        historyDb.shutdown()
        groqClient.shutdown()
    }
}