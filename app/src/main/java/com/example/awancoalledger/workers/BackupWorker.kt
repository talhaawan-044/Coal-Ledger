package com.example.awancoalledger.workers

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.awancoalledger.data.LedgerDatabase
import com.example.awancoalledger.data.LedgerRepository
import com.example.awancoalledger.utils.DataExchangeUtils
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class BackupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            Log.d("BackupWorker", "Starting auto-backup snapshot...")
            
            // 1. Get Repository
            val database = LedgerDatabase.getDatabase(applicationContext)
            val repository = LedgerRepository(database.ledgerDao())
            
            // 2. Collect Data — never let an empty database evict real backups
            val backupData = repository.getBackupData()
            val totalRecords = DataExchangeUtils.computeTotalRecords(backupData)
            if (totalRecords == 0) {
                Log.d("BackupWorker", "Skipping scheduled backup: database is empty")
                return Result.success()
            }

            val settingsRepository = com.example.awancoalledger.data.SettingsRepository(applicationContext)
            val currentUser = runCatching {
                com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
            }.getOrNull()
            val accountUid = currentUser?.takeUnless { it.isAnonymous }?.uid
            val accountEmail = currentUser?.takeUnless { it.isAnonymous }?.email
            val ownerName = settingsRepository.getOwnerName()

            val withMeta = DataExchangeUtils.withMetadata(
                data = backupData,
                appVersion = DataExchangeUtils.getAppVersionName(applicationContext),
                accountUid = accountUid,
                accountEmail = accountEmail,
                ownerName = ownerName
            )
            val json = DataExchangeUtils.serializeBackup(withMeta)

            // 3. Save into account-scoped Coal-Ledger-Backup/<account>/scheduled (max 5), or internal fallback
            val accountFolder = com.example.awancoalledger.utils.BackupFolderManager
                .resolveAccountFolderName(accountEmail, accountUid)
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val fileName = "snapshot_$timestamp.json"
            val result = com.example.awancoalledger.utils.BackupFolderManager.writeBackup(
                context = applicationContext,
                category = com.example.awancoalledger.utils.BackupCategory.SCHEDULED,
                fileName = fileName,
                json = json,
                treeUriString = settingsRepository.getBackupFolderUri(),
                accountFolder = accountFolder
            )
            if (result.success) {
                settingsRepository.setLastSnapshotAt(System.currentTimeMillis())
                Log.d("BackupWorker", "Snapshot saved (external=${result.isExternal}): $fileName")
                Result.success()
            } else {
                Result.retry()
            }
        } catch (e: Exception) {
            Log.e("BackupWorker", "Error during auto-backup", e)
            Result.retry()
        }
    }
}
