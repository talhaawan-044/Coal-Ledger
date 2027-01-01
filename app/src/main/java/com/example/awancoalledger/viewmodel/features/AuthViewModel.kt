package com.example.awancoalledger.viewmodel.features

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.awancoalledger.data.*
import com.example.awancoalledger.viewmodel.SyncStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import android.net.Uri
import android.content.Intent
import com.example.awancoalledger.utils.BackupData
import com.example.awancoalledger.utils.DataExchangeUtils
import com.example.awancoalledger.utils.ParsedBackup

class AuthViewModel(
    private val firebaseManager: FirebaseManager,
    private val syncManager: SyncManager,
    private val repository: LedgerRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val currentUser = firebaseManager.currentUser
    val isAnonymous = currentUser.map { it?.isAnonymous == true }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), firebaseManager.isAnonymous())

    private var isPendingLoginConfirmation = false
    private var pendingCredential: com.google.firebase.auth.AuthCredential? = null

    private val _showConflictDialog = MutableStateFlow(false)
    val showConflictDialog: StateFlow<Boolean> = _showConflictDialog.asStateFlow()

    private val _needsRestart = MutableStateFlow(false)
    val needsRestart: StateFlow<Boolean> = _needsRestart.asStateFlow()

    private val _isCloudSyncing = MutableStateFlow(false)
    val isCloudSyncing: StateFlow<Boolean> = _isCloudSyncing.asStateFlow()

    private val _cloudSyncError = MutableStateFlow<String?>(null)
    val cloudSyncError: StateFlow<String?> = _cloudSyncError.asStateFlow()

    init {
        val currentUserId = firebaseManager.getUserId()
        if (currentUserId == null) {
            viewModelScope.launch {
                firebaseManager.signInAnonymously()
            }
        } else if (!firebaseManager.isAnonymous()) {
            syncManager.startSync()
        }
    }

    override fun onCleared() {
        syncManager.stopSync()
        super.onCleared()
    }

    fun dismissCloudSyncError() {
        _cloudSyncError.value = null
    }

    @Volatile private var pendingReplaceOnRetry = false

    fun retryCloudRestore() {
        if (firebaseManager.getUserId() == null || firebaseManager.isAnonymous()) return
        viewModelScope.launch {
            restoreFromCloudInternal(replaceLocalData = pendingReplaceOnRetry)
        }
    }

    private suspend fun restoreFromCloudInternal(replaceLocalData: Boolean = false): Boolean {
        _cloudSyncError.value = null
        _isCloudSyncing.value = true
        syncManager.stopSync()
        val pullResult = syncManager.pullAllFromCloud(replaceLocal = replaceLocalData)
        // Keep listeners paused if a full account-switch restore failed so partial docs don't mix into un-cleared data.
        if (pullResult.isSuccess || !replaceLocalData) {
            syncManager.startSync()
        }
        _isCloudSyncing.value = false
        return if (pullResult.isSuccess) {
            pendingReplaceOnRetry = false
            _needsRestart.value = true
            true
        } else {
            if (replaceLocalData) pendingReplaceOnRetry = true
            _cloudSyncError.value = pullResult.exceptionOrNull()?.localizedMessage
                ?: "Could not finish downloading your cloud data. Please check your internet connection and retry."
            false
        }
    }

    fun linkAccount(credential: com.google.firebase.auth.AuthCredential, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            val result = firebaseManager.linkWithCredential(credential)
            if (result.isSuccess) {
                syncManager.startSync()
                syncManager.uploadAll()
                onResult(true, null)
            } else {
                val exception = result.exceptionOrNull()
                if (exception is com.google.firebase.auth.FirebaseAuthUserCollisionException) {
                    pendingCredential = credential
                    _showConflictDialog.value = true
                    onResult(false, "COLLISION")
                } else {
                    onResult(false, exception?.localizedMessage ?: "Linking Failed")
                }
            }
        }
    }

    fun handleCollisionRestore(context: Context, onSuccess: () -> Unit) {
        viewModelScope.launch {
            val credential = pendingCredential ?: return@launch
            _showConflictDialog.value = false

            // Sign in first so a failed login never wipes local data
            val result = firebaseManager.signInWithCredential(credential)
            if (result.isSuccess) {
                // Local data is only replaced inside pullAllFromCloud() after the cloud download succeeds.
                if (restoreFromCloudInternal(replaceLocalData = true)) {
                    onSuccess()
                }
            } else {
                _cloudSyncError.value = result.exceptionOrNull()?.localizedMessage
                    ?: "Sign-in failed. Your local data was not changed."
            }
            pendingCredential = null
        }
    }

    fun handleCollisionCancel() {
        _showConflictDialog.value = false
        pendingCredential = null
    }

    fun signInWithFirebase(credential: com.google.firebase.auth.AuthCredential, onResult: (Boolean, Boolean) -> Unit) {
        viewModelScope.launch {
            isPendingLoginConfirmation = true
            val result = firebaseManager.signInWithCredential(credential)
            if (result.isSuccess) {
                val (_, isNewUser) = result.getOrThrow()
                onResult(true, isNewUser)
            } else {
                isPendingLoginConfirmation = false
                onResult(false, false)
            }
        }
    }

    fun signInWithEmail(email: String, psw: String, onResult: (Boolean, Boolean, String?) -> Unit) {
        viewModelScope.launch {
            isPendingLoginConfirmation = true
            val result = firebaseManager.signInWithEmail(email, psw)
            if (result.isSuccess) {
                onResult(true, false, null)
            } else {
                isPendingLoginConfirmation = false
                onResult(false, false, result.exceptionOrNull()?.localizedMessage)
            }
        }
    }

    fun resendVerificationEmail(email: String, psw: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            val result = firebaseManager.resendVerificationEmail(email, psw)
            if (result.isSuccess) {
                onResult(true, null)
            } else {
                onResult(false, result.exceptionOrNull()?.localizedMessage)
            }
        }
    }

    fun applyActionCode(code: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            val result = firebaseManager.applyActionCode(code)
            if (result.isSuccess) {
                onResult(true, null)
            } else {
                onResult(false, result.exceptionOrNull()?.localizedMessage)
            }
        }
    }

    fun signUpWithEmail(email: String, psw: String, name: String, onResult: (Boolean, Boolean, String?) -> Unit) {
        viewModelScope.launch {
            isPendingLoginConfirmation = true
            val result = firebaseManager.signUpWithEmail(email, psw, name)
            if (result.isSuccess) {
                onResult(true, true, null)
            } else {
                isPendingLoginConfirmation = false
                onResult(false, false, result.exceptionOrNull()?.localizedMessage)
            }
        }
    }

    fun confirmLogin(isNewUser: Boolean) {
        viewModelScope.launch {
            if (isNewUser) {
                syncManager.startSync()
                syncManager.uploadAll()
            } else {
                if (firebaseManager.getUserId() == null || firebaseManager.isAnonymous()) {
                    isPendingLoginConfirmation = false
                    return@launch
                }
                // Local data is only replaced inside pullAllFromCloud() after the cloud download succeeds.
                restoreFromCloudInternal(replaceLocalData = true)
            }
            isPendingLoginConfirmation = false
        }
    }

    fun cancelLogin(context: Context) {
        firebaseManager.signOut(context) {
            isPendingLoginConfirmation = false
            syncManager.stopSync()
        }
    }

    fun signOut(context: Context, clearData: Boolean = true) {
        firebaseManager.signOut(context) {
            if (clearData) {
                viewModelScope.launch {
                    syncManager.stopSync()
                    repository.clearAllData()
                    settingsRepository.clearAll()
                    try {
                        val logoFile = java.io.File(context.filesDir, "company_logo.png")
                        if (logoFile.exists()) logoFile.delete()
                        val sigFile = java.io.File(context.filesDir, "signature.png")
                        if (sigFile.exists()) sigFile.delete()
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            } else {
                syncManager.stopSync()
            }
        }
    }

    fun getGoogleSignInClient(context: Context): com.google.android.gms.auth.api.signin.GoogleSignInClient {
        return firebaseManager.getGoogleSignInClient(context)
    }
    fun canPushToCloud(): Boolean =
        !firebaseManager.isAnonymous() && firebaseManager.getUserId() != null

    fun currentAccountUid(): String? =
        if (canPushToCloud()) firebaseManager.getUserId() else null

    fun currentAccountEmail(): String? =
        if (canPushToCloud()) firebaseManager.currentUser.value?.email else null

    fun getExportFileName(context: Context): String =
        DataExchangeUtils.buildBackupFileName(
            context = context,
            ownerName = settingsRepository.getOwnerName()
        )

    private suspend fun buildFullBackupPayload(context: Context): BackupData {
        val data = repository.getBackupData()
        val settingsMap = mapOf(
            "bizName" to settingsRepository.getBusinessName(),
            "ownerName" to settingsRepository.getOwnerName(),
            "bizPhone" to settingsRepository.getBusinessPhone(),
            "bizAddress" to settingsRepository.getBusinessAddress(),
            "darkMode" to settingsRepository.isDarkMode().toString(),
            "oilChangeInterval" to settingsRepository.getOilChangeInterval().toString()
        )
        val logoBase64 = DataExchangeUtils.fileToBase64(context, "company_logo.png")
        val sigBase64 = DataExchangeUtils.fileToBase64(context, "signature.png")
        val fullData = data.copy(
            settings = settingsMap,
            logoBase64 = logoBase64,
            signatureBase64 = sigBase64
        )
        return DataExchangeUtils.withMetadata(
            data = fullData,
            appVersion = DataExchangeUtils.getAppVersionName(context),
            accountUid = currentAccountUid(),
            accountEmail = currentAccountEmail(),
            ownerName = settingsRepository.getOwnerName()
        )
    }

    fun shareBackup(
        context: Context,
        onSuccess: (() -> Unit)? = null,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val fullData = buildFullBackupPayload(context)
                val json = DataExchangeUtils.serializeBackup(fullData)
                val fileName = getExportFileName(context)
                val file = java.io.File(context.cacheDir, fileName)
                file.writeText(json)

                val uri = androidx.core.content.FileProvider.getUriForFile(
                    context, "${context.packageName}.provider", file
                )
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    putExtra(Intent.EXTRA_SUBJECT, fileName.removeSuffix(".json"))
                    putExtra(Intent.EXTRA_TEXT, "Here is your complete Ledger Data Backup file.")
                }
                context.startActivity(Intent.createChooser(intent, "Export Ledger Data"))
                settingsRepository.setLastExportAt(System.currentTimeMillis())
                onSuccess?.invoke()
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Export Failed")
            }
        }
    }

    fun saveBackupToUri(
        context: Context,
        uri: Uri,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val fullData = buildFullBackupPayload(context)
                val json = DataExchangeUtils.serializeBackup(fullData)
                val outputStream = context.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Could not open selected destination")
                outputStream.bufferedWriter().use { it.write(json) }
                settingsRepository.setLastExportAt(System.currentTimeMillis())
                onSuccess()
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Save Failed")
            }
        }
    }

    fun shareSnapshot(
        context: Context,
        item: com.example.awancoalledger.utils.BackupSnapshotItem,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val exportName = getExportFileName(context)
                val cacheCopy = com.example.awancoalledger.utils.BackupFolderManager.copySnapshotToCache(
                    context = context,
                    item = item,
                    exportFileName = exportName
                )
                val uri = androidx.core.content.FileProvider.getUriForFile(
                    context, "${context.packageName}.provider", cacheCopy
                )
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    putExtra(Intent.EXTRA_SUBJECT, exportName.removeSuffix(".json"))
                    putExtra(Intent.EXTRA_TEXT, "Here is your Ledger snapshot backup file.")
                }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    context.startActivity(Intent.createChooser(intent, "Share Snapshot"))
                }
            } catch (e: Exception) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    onError(e.localizedMessage ?: "Share Failed")
                }
            }
        }
    }

    fun prepareRestoreFromSnapshot(
        context: Context,
        item: com.example.awancoalledger.utils.BackupSnapshotItem,
        onReady: (ParsedBackup, String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val json = com.example.awancoalledger.utils.BackupFolderManager.readSnapshotJson(context, item)
                val parsed = DataExchangeUtils.parseBackupWithPreview(
                    json = json,
                    fallbackTimestamp = item.lastModified.takeIf { it > 0L }
                )
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    if (parsed != null) {
                        onReady(parsed, item.category.label)
                    } else {
                        onError("Invalid or corrupted snapshot file.")
                    }
                }
            } catch (e: Exception) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    onError(e.localizedMessage ?: "Could not read snapshot file.")
                }
            }
        }
    }

    fun prepareRestoreFromUri(
        context: Context,
        uri: Uri,
        onReady: (ParsedBackup, String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val displayName = queryDisplayName(context, uri) ?: "Backup File"
                val inputStream = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Could not read selected file")
                val json = inputStream.bufferedReader().use { it.readText() }
                val parsed = DataExchangeUtils.parseBackupWithPreview(json)
                if (parsed != null) {
                    onReady(parsed, displayName)
                } else {
                    onError("Invalid or unsupported backup file.")
                }
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Could not read backup file.")
            }
        }
    }

    fun prepareRestoreFromFile(
        file: java.io.File,
        onReady: (ParsedBackup, String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val json = file.readText()
                val parsed = DataExchangeUtils.parseBackupWithPreview(
                    json = json,
                    fallbackTimestamp = file.lastModified().takeIf { it > 0L }
                )
                if (parsed != null) {
                    val label = when {
                        file.name.startsWith("pre_restore_") -> "Safety Snapshot"
                        file.name.startsWith("manual_") -> "Manual Snapshot"
                        else -> "Scheduled Snapshot"
                    }
                    onReady(parsed, label)
                } else {
                    onError("Invalid or corrupted snapshot file.")
                }
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Could not read snapshot file.")
            }
        }
    }

    fun performRestore(
        context: Context,
        parsed: ParsedBackup,
        pushToCloud: Boolean,
        onSuccess: (Boolean) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            try {
                // Always save a safety snapshot before replacing local data
                val safetyBackup = buildFullBackupPayload(context)
                val safetySaved = DataExchangeUtils.savePreRestoreSnapshot(
                    context = context,
                    data = safetyBackup,
                    accountUid = currentAccountUid(),
                    accountEmail = currentAccountEmail(),
                    ownerName = settingsRepository.getOwnerName()
                )

                val backupData = parsed.data
                repository.restoreData(backupData)

                backupData.settings?.let { settings ->
                    settings["bizName"]?.let { settingsRepository.setBusinessName(it) }
                    settings["ownerName"]?.let { settingsRepository.setOwnerName(it) }
                    settings["bizPhone"]?.let { settingsRepository.setBusinessPhone(it) }
                    settings["bizAddress"]?.let { settingsRepository.setBusinessAddress(it) }
                    settings["darkMode"]?.let { settingsRepository.setDarkMode(it.equals("true", ignoreCase = true)) }
                    settings["oilChangeInterval"]?.toIntOrNull()?.let { settingsRepository.setOilChangeInterval(it) }
                }

                backupData.logoBase64?.let { b64 ->
                    val logoUri = DataExchangeUtils.base64ToFile(context, b64, "company_logo.png")
                    logoUri?.let { settingsRepository.setCompanyLogoUri(it.toString()) }
                }
                backupData.signatureBase64?.let { b64 ->
                    val sigUri = DataExchangeUtils.base64ToFile(context, b64, "signature.png")
                    sigUri?.let { settingsRepository.setSignatureUri(it.toString()) }
                }

                if (pushToCloud && canPushToCloud()) {
                    runCatching { syncManager.uploadAll() }
                }

                onSuccess(safetySaved)
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Restore Failed")
            }
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? =
        runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()

    fun restoreDatabase(context: Context, uri: Uri, onSuccess: () -> Unit, onError: (String) -> Unit) {
        prepareRestoreFromUri(
            context = context,
            uri = uri,
            onReady = { parsed, _ ->
                performRestore(
                    context = context,
                    parsed = parsed,
                    pushToCloud = false,
                    onSuccess = { onSuccess() },
                    onError = onError
                )
            },
            onError = onError
        )
    }

    fun restoreSnapshot(context: Context, file: java.io.File, onSuccess: () -> Unit, onError: (String) -> Unit) {
        prepareRestoreFromFile(
            file = file,
            onReady = { parsed, _ ->
                performRestore(
                    context = context,
                    parsed = parsed,
                    pushToCloud = false,
                    onSuccess = { onSuccess() },
                    onError = onError
                )
            },
            onError = onError
        )
    }

}
