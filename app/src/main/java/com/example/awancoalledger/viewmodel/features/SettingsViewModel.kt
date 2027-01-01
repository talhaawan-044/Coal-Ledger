package com.example.awancoalledger.viewmodel.features

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.awancoalledger.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val syncManager: SyncManager,
    private val repository: LedgerRepository,
    private val firebaseManager: FirebaseManager
) : ViewModel() {

    val isDarkMode = settingsRepository.getSettingsFlow()
        .map { settingsRepository.isDarkMode() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.isDarkMode())

    val themeMode = settingsRepository.getSettingsFlow()
        .map { settingsRepository.getThemeMode() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.getThemeMode())

    val accentColorHex = settingsRepository.getSettingsFlow()
        .map { settingsRepository.getAccentColorHex() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.getAccentColorHex())

    val isLiquidGlassEnabled = settingsRepository.getSettingsFlow()
        .map { settingsRepository.isLiquidGlassEnabled() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.isLiquidGlassEnabled())

    val liquidGlassIntensity = settingsRepository.getSettingsFlow()
        .map { settingsRepository.getLiquidGlassIntensity() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.getLiquidGlassIntensity())

    private val _isLocked = MutableStateFlow(settingsRepository.isAppLockEnabled())
    val isLocked = _isLocked.asStateFlow()

    val isAppLockEnabled = settingsRepository.getSettingsFlow()
        .map { settingsRepository.isAppLockEnabled() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.isAppLockEnabled())

    val ownerName = settingsRepository.getOwnerNameFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.getOwnerName())

    val businessName = settingsRepository.getSettingsFlow()
        .map { settingsRepository.getBusinessName() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.getBusinessName())

    val businessPhone = settingsRepository.getSettingsFlow()
        .map { settingsRepository.getBusinessPhone() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.getBusinessPhone())

    val businessAddress = settingsRepository.getSettingsFlow()
        .map { settingsRepository.getBusinessAddress() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.getBusinessAddress())

    val oilChangeInterval = settingsRepository.getSettingsFlow().map { settingsRepository.getOilChangeInterval() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.getOilChangeInterval())
    val countryConfig = settingsRepository.getCountryConfigFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SUPPORTED_COUNTRIES.find { it.code == settingsRepository.getDefaultCountryCode() } ?: CountryConfig("Custom", settingsRepository.getDefaultCountryCode(), 15))

    val isBiometricsEnabled = settingsRepository.getSettingsFlow()
        .map { settingsRepository.isBiometricsEnabled() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.isBiometricsEnabled())

    val autoLockTimeoutSeconds = settingsRepository.getSettingsFlow()
        .map { settingsRepository.getAutoLockTimeoutSeconds() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.getAutoLockTimeoutSeconds())

    val isHideScreenPreviewEnabled = settingsRepository.getSettingsFlow()
        .map { settingsRepository.isHideScreenPreviewEnabled() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.isHideScreenPreviewEnabled())

    val isUsingDefaultPin = settingsRepository.getSettingsFlow()
        .map { !settingsRepository.isPinConfigured() || settingsRepository.getAppPin() == "1234" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), !settingsRepository.isPinConfigured() || settingsRepository.getAppPin() == "1234")

    private var lastBackgroundAt: Long = 0L

    val companyLogoUri = settingsRepository.getSettingsFlow()
        .map { settingsRepository.getCompanyLogoUri()?.let { Uri.parse(it) } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.getCompanyLogoUri()?.let { Uri.parse(it) })

    val signatureUri = settingsRepository.getSettingsFlow()
        .map { settingsRepository.getSignatureUri()?.let { Uri.parse(it) } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.getSignatureUri()?.let { Uri.parse(it) })

    private val _isLogoUploading = MutableStateFlow(false)
    val isLogoUploading = _isLogoUploading.asStateFlow()

    private val _isSignatureUploading = MutableStateFlow(false)
    val isSignatureUploading = _isSignatureUploading.asStateFlow()

    val isGridView = settingsRepository.getSettingsFlow()
        .map { settingsRepository.isGridView() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.isGridView())

    val dockItems = settingsRepository.getSettingsFlow()
        .map { settingsRepository.getDockItems() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.getDockItems())

    val lastExportAt = settingsRepository.getSettingsFlow()
        .map { settingsRepository.getLastExportAt() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.getLastExportAt())

    val lastSnapshotAt = settingsRepository.getSettingsFlow()
        .map { settingsRepository.getLastSnapshotAt() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.getLastSnapshotAt())

    val backupFolderUri = settingsRepository.getSettingsFlow()
        .map { settingsRepository.getBackupFolderUri() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.getBackupFolderUri())

    val backupFolderLabel = settingsRepository.getSettingsFlow()
        .map { settingsRepository.getBackupFolderLabel() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), settingsRepository.getBackupFolderLabel())

    private val _needsBackupFolderSetup = MutableStateFlow(false)
    val needsBackupFolderSetup = _needsBackupFolderSetup.asStateFlow()

    fun checkBackupFolderSetup(context: Context) {
        val uri = settingsRepository.getBackupFolderUri()
        val hasValid = com.example.awancoalledger.utils.BackupFolderManager.hasValidFolderPermission(context, uri)
        if (hasValid) {
            _needsBackupFolderSetup.value = false
        } else {
            _needsBackupFolderSetup.value = !settingsRepository.isBackupFolderSkipped()
        }
    }

    fun skipBackupFolderSetup() {
        settingsRepository.setBackupFolderSkipped(true)
        _needsBackupFolderSetup.value = false
    }

    private fun currentSignedInAccount(): Pair<String?, String?> {
        if (firebaseManager.isAnonymous()) return null to null
        val user = firebaseManager.currentUser.value ?: return null to null
        return user.uid to user.email
    }

    fun configureBackupFolder(
        context: Context,
        treeUri: Uri,
        onResult: (com.example.awancoalledger.utils.BackupFolderSetupResult) -> Unit
    ) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val granted = com.example.awancoalledger.utils.BackupFolderManager.takePersistablePermission(context, treeUri)
            val (accountUid, accountEmail) = currentSignedInAccount()
            val accountFolder = com.example.awancoalledger.utils.BackupFolderManager
                .resolveAccountFolderName(accountEmail, accountUid)
            val result = if (!granted) {
                com.example.awancoalledger.utils.BackupFolderSetupResult(
                    success = false,
                    error = "Could not save folder permission. Please try choosing the folder again."
                )
            } else {
                com.example.awancoalledger.utils.BackupFolderManager.initializeFolderStructure(
                    context = context,
                    treeUri = treeUri,
                    accountFolder = accountFolder
                )
            }
            if (result.success) {
                settingsRepository.setBackupFolderUri(treeUri.toString())
                settingsRepository.setBackupFolderLabel(result.displayLabel)
                settingsRepository.setBackupFolderSkipped(false)
                _needsBackupFolderSetup.value = false
                refreshSnapshots(context)
            }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                onResult(result)
            }
        }
    }

    fun toggleDarkMode(enabled: Boolean) { settingsRepository.setDarkMode(enabled); syncAfterWrite() }
    fun setThemeMode(mode: String) { settingsRepository.setThemeMode(mode); syncAfterWrite() }
    fun toggleLiquidGlass(enabled: Boolean) { settingsRepository.setLiquidGlassEnabled(enabled); syncAfterWrite() }
    fun setLiquidGlassIntensity(value: Int) = settingsRepository.setLiquidGlassIntensity(value)
    fun toggleAppLock(enabled: Boolean) { settingsRepository.setAppLockEnabled(enabled); if (!enabled) _isLocked.value = false; syncAfterWrite() }
    fun toggleBiometrics(enabled: Boolean) { settingsRepository.setBiometricsEnabled(enabled); syncAfterWrite() }
    fun setAutoLockTimeoutSeconds(seconds: Int) { settingsRepository.setAutoLockTimeoutSeconds(seconds) }
    fun toggleHideScreenPreview(enabled: Boolean) { settingsRepository.setHideScreenPreviewEnabled(enabled) }
    fun toggleGridView(enabled: Boolean) { settingsRepository.setGridView(enabled) }
    fun setPinAndEnable(pin: String) { settingsRepository.setAppPin(pin); settingsRepository.setAppLockEnabled(true); _isLocked.value = false; syncAfterWrite() }
    fun changePin(newPin: String) { settingsRepository.setAppPin(newPin); _isLocked.value = false; syncAfterWrite() }
    fun verifyPin(pin: String): Boolean = pin == settingsRepository.getAppPin()
    fun unlock(pin: String): Boolean { if (pin == settingsRepository.getAppPin()) { _isLocked.value = false; return true }; return false }
    fun unlockWithBiometrics() { _isLocked.value = false }
    fun lock() { if (settingsRepository.isAppLockEnabled()) _isLocked.value = true }
    fun onAppBackgrounded() {
        if (settingsRepository.isAppLockEnabled()) {
            lastBackgroundAt = System.currentTimeMillis()
        }
    }
    fun onAppForegrounded() {
        val bgAt = lastBackgroundAt
        lastBackgroundAt = 0L
        if (!settingsRepository.isAppLockEnabled() || bgAt <= 0L) return
        val timeoutSeconds = settingsRepository.getAutoLockTimeoutSeconds()
        if (timeoutSeconds == SettingsRepository.AUTO_LOCK_ON_RESTART) return
        val elapsedMs = System.currentTimeMillis() - bgAt
        if (elapsedMs >= timeoutSeconds * 1000L) {
            _isLocked.value = true
        }
    }
    fun updateAccentColorHex(hex: String) { settingsRepository.setAccentColorHex(hex); syncAfterWrite() }
    fun updateOwnerName(name: String) { settingsRepository.setOwnerName(name); syncAfterWrite() }
    fun updateBusinessName(name: String) { settingsRepository.setBusinessName(name); syncAfterWrite() }
    fun updateBusinessPhone(phone: String) { settingsRepository.setBusinessPhone(phone); syncAfterWrite() }
    fun updateBusinessAddress(address: String) { settingsRepository.setBusinessAddress(address); syncAfterWrite() }
    fun updateCountryCode(code: String) { settingsRepository.setDefaultCountryCode(code); syncAfterWrite() }
    fun updateDockItems(items: List<String>) { settingsRepository.setDockItems(items); syncAfterWrite() }
    fun setOilChangeIntervalKm(interval: Int) { settingsRepository.setOilChangeInterval(interval); syncAfterWrite() }

    fun updateCompanyLogoUri(context: Context, uri: Uri?) {
        viewModelScope.launch {
            if (uri == null) {
                runCatching {
                    val file = java.io.File(context.filesDir, "company_logo.png")
                    if (file.exists()) file.delete()
                }
                settingsRepository.setCompanyLogoUri(null)
                settingsRepository.setCompanyLogoCleared(true)
                settingsRepository.setSettingsLastUpdated(System.currentTimeMillis())
                syncManager.uploadSettings()
            } else {
                _isLogoUploading.value = true
                val internalUri = com.example.awancoalledger.utils.DataExchangeUtils.copyImageToInternal(context, uri, "company_logo.png")
                if (internalUri != null) {
                    settingsRepository.setCompanyLogoCleared(false)
                    settingsRepository.setCompanyLogoUri("${internalUri}?ts=${System.currentTimeMillis()}")
                    settingsRepository.setSettingsLastUpdated(System.currentTimeMillis())
                    syncManager.uploadSettings()
                }
                _isLogoUploading.value = false
            }
        }
    }

    fun updateSignatureUri(context: Context, uri: Uri?) {
        viewModelScope.launch {
            if (uri == null) {
                runCatching {
                    val file = java.io.File(context.filesDir, "signature.png")
                    if (file.exists()) file.delete()
                }
                settingsRepository.setSignatureUri(null)
                settingsRepository.setSignatureCleared(true)
                settingsRepository.setSettingsLastUpdated(System.currentTimeMillis())
                syncManager.uploadSettings()
            } else {
                _isSignatureUploading.value = true
                val internalUri = com.example.awancoalledger.utils.DataExchangeUtils.copyImageToInternal(context, uri, "signature.png")
                if (internalUri != null) {
                    settingsRepository.setSignatureCleared(false)
                    settingsRepository.setSignatureUri("${internalUri}?ts=${System.currentTimeMillis()}")
                    settingsRepository.setSettingsLastUpdated(System.currentTimeMillis())
                    syncManager.uploadSettings()
                }
                _isSignatureUploading.value = false
            }
        }
    }

    private fun syncAfterWrite() {
        settingsRepository.setSettingsLastUpdated(System.currentTimeMillis())
        viewModelScope.launch { syncManager.uploadSettings() }
    }
    
    // Backup & Restore
    private val _autoSnapshots = MutableStateFlow<List<com.example.awancoalledger.utils.BackupSnapshotItem>>(emptyList())
    val autoSnapshots = _autoSnapshots.asStateFlow()

    private var lastManualSnapshotTime = 0L

    fun refreshSnapshots(context: Context) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val items = com.example.awancoalledger.utils.BackupFolderManager.listSnapshots(
                context = context,
                treeUriString = settingsRepository.getBackupFolderUri()
            )
            _autoSnapshots.value = items
        }
    }

    fun createManualSnapshot(context: Context, onResult: (Boolean) -> Unit) {
        val now = System.currentTimeMillis()
        if (now - lastManualSnapshotTime < 5000) { onResult(false); return }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val success = try {
                val data = repository.getBackupData()
                val (accountUid, accountEmail) = currentSignedInAccount()
                val accountFolder = com.example.awancoalledger.utils.BackupFolderManager
                    .resolveAccountFolderName(accountEmail, accountUid)
                val withMeta = com.example.awancoalledger.utils.DataExchangeUtils.withMetadata(
                    data = data,
                    appVersion = com.example.awancoalledger.utils.DataExchangeUtils.getAppVersionName(context),
                    accountUid = accountUid,
                    accountEmail = accountEmail,
                    ownerName = settingsRepository.getOwnerName()
                )
                val json = com.example.awancoalledger.utils.DataExchangeUtils.serializeBackup(withMeta)
                val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.getDefault())
                    .format(java.util.Date())
                val writeResult = com.example.awancoalledger.utils.BackupFolderManager.writeBackup(
                    context = context,
                    category = com.example.awancoalledger.utils.BackupCategory.MANUAL,
                    fileName = "manual_$stamp.json",
                    json = json,
                    treeUriString = settingsRepository.getBackupFolderUri(),
                    accountFolder = accountFolder
                )
                if (writeResult.success) {
                    val savedAt = System.currentTimeMillis()
                    settingsRepository.setLastSnapshotAt(savedAt)
                    lastManualSnapshotTime = savedAt
                    _autoSnapshots.value = com.example.awancoalledger.utils.BackupFolderManager.listSnapshots(
                        context = context,
                        treeUriString = settingsRepository.getBackupFolderUri()
                    )
                }
                writeResult.success
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("SettingsViewModel", "Manual backup snapshot failed", e)
                false
            }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                onResult(success)
            }
        }
    }
}
