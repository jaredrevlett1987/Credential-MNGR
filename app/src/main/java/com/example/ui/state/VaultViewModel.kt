package com.example.ui.state

import android.app.Application
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.VaultDatabase
import com.example.data.model.CredentialCategory
import com.example.data.model.CredentialRecord
import com.example.data.model.DetectedCredential
import com.example.data.model.ScanSessionRecord
import com.example.data.model.ScanSourceType
import com.example.data.repository.VaultRepository
import androidx.camera.core.ImageProxy
import com.example.scanner.CameraXOcrProcessingService
import com.example.scanner.OnDeviceScannerEngine
import com.example.scanner.ScanBatchResult
import com.example.scanner.ScanProgress
import com.example.security.PasswordStrengthLevel
import com.example.security.SecurityPreferences
import com.example.security.VaultCryptoManager
import com.example.security.VaultSecuritySettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class VaultAuditSummary(
    val totalCount: Int = 0,
    val hygieneScore: Int = 100,
    val weakCredentials: List<CredentialRecord> = emptyList(),
    val reusedPasswordsCount: Int = 0,
    val reusedCredentials: List<CredentialRecord> = emptyList(),
    val missingPasswordCount: Int = 0,
    val scannedFromPhotosOrDocsCount: Int = 0
)

sealed interface ScannerUiState {
    data object Idle : ScannerUiState
    data class Scanning(val progress: ScanProgress) : ScannerUiState
    data class Review(
        val candidates: List<DetectedCredential>,
        val rawText: String,
        val sourceType: ScanSourceType,
        val sourceLabel: String,
        val itemsScanned: Int,
        val errorMessage: String? = null
    ) : ScannerUiState
}

data class ServiceFilterOption(
    val serviceName: String,
    val count: Int
)

enum class CredentialSortOrder(val label: String) {
    RECENT("Recent"),
    SERVICE_ASC("Service A–Z"),
    SERVICE_DESC("Service Z–A")
}

object CredentialFilterEngine {
    fun extractServiceOptions(credentials: List<CredentialRecord>): List<ServiceFilterOption> =
        credentials
            .map { it.title.trim() }
            .filter { it.isNotEmpty() }
            .groupBy { it.lowercase() }
            .values
            .map { group ->
                ServiceFilterOption(
                    serviceName = group.first(),
                    count = group.size
                )
            }
            .sortedBy { it.serviceName.lowercase() }

    fun filterAndSort(
        credentials: List<CredentialRecord>,
        searchQuery: String,
        selectedServiceName: String?,
        selectedCategory: CredentialCategory?,
        favoritesOnly: Boolean,
        sortOrder: CredentialSortOrder
    ): List<CredentialRecord> {
        val trimmedQuery = searchQuery.trim().lowercase()
        val normalizedService = selectedServiceName?.trim()?.lowercase()

        val filtered = credentials.filter { rec ->
            val matchesFav = !favoritesOnly || rec.isFavorite
            val matchesCat = selectedCategory == null || rec.category == selectedCategory
            val matchesService = normalizedService.isNullOrEmpty() ||
                rec.title.trim().equals(normalizedService, ignoreCase = true)
            val matchesQuery = trimmedQuery.isEmpty() ||
                rec.title.lowercase().contains(trimmedQuery) ||
                rec.username.lowercase().contains(trimmedQuery) ||
                rec.website.lowercase().contains(trimmedQuery) ||
                rec.category.displayName.lowercase().contains(trimmedQuery) ||
                rec.notes.lowercase().contains(trimmedQuery)
            matchesFav && matchesCat && matchesService && matchesQuery
        }

        return when (sortOrder) {
            CredentialSortOrder.RECENT -> filtered.sortedWith(
                compareByDescending<CredentialRecord> { it.isFavorite }
                    .thenByDescending { it.updatedAt }
            )
            CredentialSortOrder.SERVICE_ASC -> filtered.sortedWith(
                compareBy<CredentialRecord> { it.title.lowercase() }
                    .thenBy { it.username.lowercase() }
            )
            CredentialSortOrder.SERVICE_DESC -> filtered.sortedWith(
                compareByDescending<CredentialRecord> { it.title.lowercase() }
                    .thenBy { it.username.lowercase() }
            )
        }
    }
}

data class VaultUiState(
    val credentials: List<CredentialRecord> = emptyList(),
    val filteredCredentials: List<CredentialRecord> = emptyList(),
    val searchQuery: String = "",
    val selectedServiceName: String? = null,
    val availableServices: List<ServiceFilterOption> = emptyList(),
    val sortOrder: CredentialSortOrder = CredentialSortOrder.RECENT,
    val selectedCategory: CredentialCategory? = null,
    val favoritesOnly: Boolean = false,
    val categoryCounts: Map<CredentialCategory, Int> = emptyMap(),
    val auditSummary: VaultAuditSummary = VaultAuditSummary(),
    val recentSessions: List<ScanSessionRecord> = emptyList(),
    val securitySettings: VaultSecuritySettings = VaultSecuritySettings(),
    val isHardwareKeystoreBacked: Boolean = true,
    val isVaultLocked: Boolean = false,
    val lockErrorMessage: String? = null,
    val snackbarMessage: String? = null
)

class VaultViewModel(application: Application) : AndroidViewModel(application) {

    private val cryptoManager = VaultCryptoManager()
    private val securityPrefs = SecurityPreferences(application)
    private val repository = VaultRepository(
        dao = VaultDatabase.getInstance(application).vaultDao(),
        crypto = cryptoManager
    )
    private val scannerEngine = OnDeviceScannerEngine(application)
    val cameraOcrService = CameraXOcrProcessingService(application)

    private val _searchQuery = MutableStateFlow("")
    private val _selectedServiceName = MutableStateFlow<String?>(null)
    private val _sortOrder = MutableStateFlow(CredentialSortOrder.RECENT)
    private val _selectedCategory = MutableStateFlow<CredentialCategory?>(null)
    private val _favoritesOnly = MutableStateFlow(false)
    private val _isVaultLocked = MutableStateFlow(false)
    private val _lockErrorMessage = MutableStateFlow<String?>(null)
    private val _snackbarMessage = MutableStateFlow<String?>(null)

    private val _scannerState = MutableStateFlow<ScannerUiState>(ScannerUiState.Idle)
    val scannerState: StateFlow<ScannerUiState> = _scannerState.asStateFlow()

    private var clipboardClearJob: Job? = null
    private var initialLockEvaluated = false

    private data class FilterCriteria(
        val query: String,
        val serviceName: String?,
        val category: CredentialCategory?,
        val favoritesOnly: Boolean,
        val sortOrder: CredentialSortOrder
    )

    private val filterCriteriaFlow = combine(
        _searchQuery,
        _selectedServiceName,
        _selectedCategory,
        _favoritesOnly,
        _sortOrder
    ) { q, service, cat, fav, sort ->
        FilterCriteria(q, service, cat, fav, sort)
    }

    val uiState: StateFlow<VaultUiState> = combine(
        repository.allCredentials,
        repository.recentScanSessions,
        securityPrefs.settingsFlow,
        filterCriteriaFlow,
        combine(_isVaultLocked, _lockErrorMessage, _snackbarMessage) { locked, err, snack -> Triple(locked, err, snack) }
    ) { allCreds, sessions, settings, criteria, lockTriple ->
        val (isLocked, lockErr, snack) = lockTriple

        val availableServices = CredentialFilterEngine.extractServiceOptions(allCreds)
        // Clear stale service filter if that service was deleted/renamed
        val activeService = criteria.serviceName?.takeIf { selected ->
            availableServices.any { it.serviceName.equals(selected, ignoreCase = true) }
        }

        val filtered = CredentialFilterEngine.filterAndSort(
            credentials = allCreds,
            searchQuery = criteria.query,
            selectedServiceName = activeService,
            selectedCategory = criteria.category,
            favoritesOnly = criteria.favoritesOnly,
            sortOrder = criteria.sortOrder
        )

        val counts = CredentialCategory.entries.associateWith { cat ->
            allCreds.count { it.category == cat }
        }

        VaultUiState(
            credentials = allCreds,
            filteredCredentials = filtered,
            searchQuery = criteria.query,
            selectedServiceName = activeService,
            availableServices = availableServices,
            sortOrder = criteria.sortOrder,
            selectedCategory = criteria.category,
            favoritesOnly = criteria.favoritesOnly,
            categoryCounts = counts,
            auditSummary = computeAudit(allCreds),
            recentSessions = sessions,
            securitySettings = settings,
            isHardwareKeystoreBacked = cryptoManager.isHardwareKeystoreAvailable,
            isVaultLocked = isLocked,
            lockErrorMessage = lockErr,
            snackbarMessage = snack
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = VaultUiState()
    )

    init {
        viewModelScope.launch {
            val initialSettings = securityPrefs.settingsFlow.first()
            if (!initialLockEvaluated) {
                initialLockEvaluated = true
                if (initialSettings.pinLockEnabled && initialSettings.pinHash.isNotBlank()) {
                    _isVaultLocked.value = true
                }
            }
        }
    }

    fun observeCredential(id: Long): Flow<CredentialRecord?> = repository.observeCredential(id)

    suspend fun loadCredentialForEdit(id: Long): CredentialRecord? =
        if (id > 0L) repository.getCredential(id) else null

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun onServiceNameSelected(serviceName: String?) {
        _selectedServiceName.value = serviceName
    }

    fun onSortOrderChanged(sortOrder: CredentialSortOrder) {
        _sortOrder.value = sortOrder
    }

    fun onCategorySelected(category: CredentialCategory?) {
        _selectedCategory.value = category
    }

    fun onToggleFavoritesOnly() {
        _favoritesOnly.update { !it }
    }

    fun clearFilters() {
        _searchQuery.value = ""
        _selectedServiceName.value = null
        _selectedCategory.value = null
        _favoritesOnly.value = false
    }

    fun toggleFavorite(record: CredentialRecord) {
        viewModelScope.launch {
            repository.toggleFavorite(record.id, record.isFavorite)
        }
    }

    fun saveManualOrEditedCredential(record: CredentialRecord, onSaved: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val savedId = repository.saveCredential(record)
            showSnackbar("Encrypted and saved to local vault")
            onSaved(savedId)
        }
    }

    fun deleteCredential(id: Long, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteCredential(id)
            showSnackbar("Encrypted record permanently erased")
            onDeleted()
        }
    }

    fun generateStrongPassword(): String = cryptoManager.generateStrongPassword(18)

    // --- Scanning Pipeline ---

    fun scanGooglePhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _scannerState.value = ScannerUiState.Scanning(
                ScanProgress(1, uris.size, "Google Photos")
            )
            val result = scannerEngine.scanImageUris(
                uris = uris,
                sourceType = ScanSourceType.GOOGLE_PHOTOS,
                onProgress = { progress ->
                    _scannerState.value = ScannerUiState.Scanning(progress)
                }
            )
            publishScanResult(result)
        }
    }

    fun scanDocuments(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _scannerState.value = ScannerUiState.Scanning(
                ScanProgress(1, uris.size, "Documents")
            )
            val result = scannerEngine.scanDocumentUris(
                uris = uris,
                onProgress = { progress ->
                    _scannerState.value = ScannerUiState.Scanning(progress)
                }
            )
            publishScanResult(result)
        }
    }

    fun scanCameraCapture(uri: Uri, tempFile: File?) {
        viewModelScope.launch {
            _scannerState.value = ScannerUiState.Scanning(
                ScanProgress(1, 1, "CameraX Document OCR")
            )
            val ocrResult = cameraOcrService.processCapturedFile(
                uri = uri,
                tempFile = tempFile,
                sourceLabel = "CameraX Document Scan",
                shredTempFile = true
            )
            publishScanResult(ocrResult.toScanBatchResult())
        }
    }

    fun scanCameraImageProxy(imageProxy: ImageProxy) {
        viewModelScope.launch {
            _scannerState.value = ScannerUiState.Scanning(
                ScanProgress(1, 1, "CameraX Frame OCR")
            )
            val ocrResult = cameraOcrService.processImageProxy(
                imageProxy = imageProxy,
                sourceLabel = "CameraX Document Scan"
            )
            publishScanResult(ocrResult.toScanBatchResult())
        }
    }

    fun scanPastedText(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            _scannerState.value = ScannerUiState.Scanning(
                ScanProgress(1, 1, "Text Snippet")
            )
            val result = scannerEngine.scanPastedText(text)
            publishScanResult(result)
        }
    }

    private fun publishScanResult(result: ScanBatchResult) {
        _scannerState.value = ScannerUiState.Review(
            candidates = result.candidates,
            rawText = result.rawExtractedText,
            sourceType = result.sourceType,
            sourceLabel = result.sourceLabel,
            itemsScanned = result.itemsScanned,
            errorMessage = result.errorMessage
        )
    }

    fun toggleCandidateSelection(tempId: String) {
        _scannerState.update { state ->
            if (state is ScannerUiState.Review) {
                state.copy(
                    candidates = state.candidates.map {
                        if (it.tempId == tempId) it.copy(isSelected = !it.isSelected) else it
                    }
                )
            } else state
        }
    }

    fun updateCandidate(updated: DetectedCredential) {
        _scannerState.update { state ->
            if (state is ScannerUiState.Review) {
                state.copy(
                    candidates = state.candidates.map {
                        if (it.tempId == updated.tempId) updated else it
                    }
                )
            } else state
        }
    }

    fun commitSelectedCandidates(onCommitted: () -> Unit = {}) {
        val current = _scannerState.value as? ScannerUiState.Review ?: return
        val selected = current.candidates.filter { it.isSelected }
        viewModelScope.launch {
            val savedCount = repository.saveDetectedCredentials(selected)
            repository.logScanSession(
                sourceType = current.sourceType,
                sourceLabel = current.sourceLabel,
                itemsScanned = current.itemsScanned,
                credentialsFound = current.candidates.size,
                credentialsSaved = savedCount
            )
            _scannerState.value = ScannerUiState.Idle
            showSnackbar("Encrypted $savedCount credential${if (savedCount == 1) "" else "s"} into local vault")
            onCommitted()
        }
    }

    fun dismissScanReview() {
        val current = _scannerState.value as? ScannerUiState.Review
        if (current != null && current.itemsScanned > 0) {
            viewModelScope.launch {
                repository.logScanSession(
                    sourceType = current.sourceType,
                    sourceLabel = current.sourceLabel,
                    itemsScanned = current.itemsScanned,
                    credentialsFound = current.candidates.size,
                    credentialsSaved = 0
                )
            }
        }
        _scannerState.value = ScannerUiState.Idle
    }

    // --- Secure Clipboard ---

    fun copyToClipboard(label: String, text: String, isSensitive: Boolean) {
        val ctx = getApplication<Application>()
        val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = ClipData.newPlainText(label, text)
        if (isSensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        clipboard.setPrimaryClip(clip)

        val autoClear = uiState.value.securitySettings.autoClearClipboard
        if (isSensitive && autoClear) {
            showSnackbar("Secret copied securely — auto-clears in 30s")
            clipboardClearJob?.cancel()
            clipboardClearJob = viewModelScope.launch {
                delay(30_000L)
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        clipboard.clearPrimaryClip()
                    } else {
                        clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                    }
                }
            }
        } else {
            showSnackbar("$label copied")
        }
    }

    // --- Security & Lock ---

    fun setupMasterPin(pin: String) {
        if (pin.length < 4) return
        viewModelScope.launch {
            val (salt, hash) = cryptoManager.hashPin(pin)
            securityPrefs.saveMasterPin(salt, hash)
            _isVaultLocked.value = false
            _lockErrorMessage.value = null
            showSnackbar("Master PIN enabled")
        }
    }

    fun disableMasterPin() {
        viewModelScope.launch {
            securityPrefs.disableMasterPin()
            _isVaultLocked.value = false
            _lockErrorMessage.value = null
            showSnackbar("Master PIN removed")
        }
    }

    fun unlockWithPin(pin: String): Boolean {
        val settings = uiState.value.securitySettings
        val ok = cryptoManager.verifyPin(pin, settings.pinSalt, settings.pinHash)
        if (ok) {
            _isVaultLocked.value = false
            _lockErrorMessage.value = null
        } else {
            _lockErrorMessage.value = "Incorrect PIN. Try again."
        }
        return ok
    }

    fun unlockWithBiometricSuccess() {
        _isVaultLocked.value = false
        _lockErrorMessage.value = null
    }

    fun lockVaultNow() {
        if (uiState.value.securitySettings.pinLockEnabled) {
            _isVaultLocked.value = true
            _lockErrorMessage.value = null
        } else {
            showSnackbar("Set a Master PIN first to lock your vault")
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            securityPrefs.setBiometricEnabled(enabled)
        }
    }

    fun setScreenShieldEnabled(enabled: Boolean) {
        viewModelScope.launch {
            securityPrefs.setScreenShieldEnabled(enabled)
        }
    }

    fun setAutoClearClipboard(enabled: Boolean) {
        viewModelScope.launch {
            securityPrefs.setAutoClearClipboard(enabled)
        }
    }

    fun setDarkModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            securityPrefs.setDarkModeEnabled(enabled)
        }
    }

    fun wipeLocalDatabase() {
        viewModelScope.launch {
            repository.wipeAllData()
            showSnackbar("Local encrypted vault wiped clean")
        }
    }

    fun showSnackbar(message: String) {
        _snackbarMessage.value = message
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    private fun computeAudit(records: List<CredentialRecord>): VaultAuditSummary {
        if (records.isEmpty()) return VaultAuditSummary()
        val withPasswords = records.filter { it.password.isNotBlank() }
        val weak = withPasswords.filter {
            VaultCryptoManager.evaluatePasswordStrength(it.password).level == PasswordStrengthLevel.WEAK
        }
        val passwordGroups = withPasswords.groupBy { it.password }.filterValues { it.size > 1 }
        val reusedList = passwordGroups.values.flatten()
        val missingPass = records.count { it.password.isBlank() }
        val scannedCount = records.count { it.sourceType != ScanSourceType.MANUAL }

        val avgStrength = if (withPasswords.isEmpty()) 75 else {
            withPasswords.map { VaultCryptoManager.evaluatePasswordStrength(it.password).score }
                .average().toInt()
        }
        val reusePenalty = (reusedList.size * 8).coerceAtMost(35)
        val weakPenalty = (weak.size * 10).coerceAtMost(40)
        val score = (avgStrength - reusePenalty - weakPenalty + 15).coerceIn(10, 100)

        return VaultAuditSummary(
            totalCount = records.size,
            hygieneScore = score,
            weakCredentials = weak,
            reusedPasswordsCount = passwordGroups.size,
            reusedCredentials = reusedList,
            missingPasswordCount = missingPass,
            scannedFromPhotosOrDocsCount = scannedCount
        )
    }

    override fun onCleared() {
        super.onCleared()
        scannerEngine.close()
        cameraOcrService.close()
    }
}
