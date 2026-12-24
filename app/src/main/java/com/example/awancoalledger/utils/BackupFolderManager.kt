package com.example.awancoalledger.utils

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import java.io.File

enum class BackupCategory(val folderName: String, val label: String) {
    SCHEDULED("scheduled", "Scheduled Snapshot"),
    MANUAL("manual", "Manual Snapshot"),
    PRE_RESTORE("pre-restore", "Safety Snapshot")
}

data class BackupSnapshotItem(
    val id: String,
    val name: String,
    val category: BackupCategory,
    val lastModified: Long,
    val sizeBytes: Long,
    val uri: Uri,
    val isExternal: Boolean,
    val accountFolder: String = BackupFolderManager.LOCAL_ACCOUNT_FOLDER,
    val accountEmail: String? = null,
    val accountUid: String? = null,
    val ownerName: String? = null
)

data class BackupWriteResult(
    val success: Boolean,
    val isExternal: Boolean,
    val name: String? = null
)

data class BackupFolderSetupResult(
    val success: Boolean,
    val displayLabel: String = "",
    val existingBackupCount: Int = 0,
    val migratedBackupCount: Int = 0,
    val error: String? = null
)

object BackupFolderManager {
    private const val TAG = "BackupFolderManager"
    const val ROOT_FOLDER_NAME = "Coal-Ledger-Backup"
    const val LOCAL_ACCOUNT_FOLDER = "local"
    const val MAX_BACKUPS_PER_CATEGORY = 5
    private const val MIME_DIR = DocumentsContract.Document.MIME_TYPE_DIR
    private const val MIME_JSON = "application/json"

    /**
     * Pure helper returning IDs of the oldest entries beyond [maxKeep].
     */
    fun selectOldestToDelete(
        entries: List<Pair<String, Long>>,
        maxKeep: Int = MAX_BACKUPS_PER_CATEGORY
    ): List<String> {
        if (maxKeep < 0 || entries.size <= maxKeep) return emptyList()
        return entries
            .sortedBy { it.second }
            .take(entries.size - maxKeep)
            .map { it.first }
    }

    /**
     * Builds a stable, filesystem-safe subfolder name per account (or "local" for guest mode).
     */
    fun resolveAccountFolderName(accountEmail: String?, accountUid: String?): String {
        val uid = accountUid?.trim().orEmpty()
        if (uid.isEmpty()) return LOCAL_ACCOUNT_FOLDER
        val shortUid = uid.filter { it.isLetterOrDigit() }.take(6).lowercase().ifEmpty { "acct" }
        val emailLocal = accountEmail
            ?.substringBefore("@")
            ?.trim()
            ?.lowercase()
            ?.replace(Regex("[^a-z0-9]+"), "-")
            ?.trim('-')
            ?.take(20)
            .orEmpty()
        return if (emailLocal.isNotEmpty()) "${emailLocal}_$shortUid" else "acct_$shortUid"
    }

    fun takePersistablePermission(context: Context, treeUri: Uri): Boolean {
        return try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to persist folder permission for $treeUri", e)
            false
        }
    }

    fun hasValidFolderPermission(context: Context, uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        return try {
            val treeUri = Uri.parse(uriString)
            val hasGrant = context.contentResolver.persistedUriPermissions.any { perm ->
                perm.uri == treeUri && perm.isReadPermission && perm.isWritePermission
            }
            if (!hasGrant) return false
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
            documentExists(context.contentResolver, rootDocUri)
        } catch (e: Exception) {
            Log.w(TAG, "Backup folder permission check failed for $uriString", e)
            false
        }
    }

    fun initializeFolderStructure(
        context: Context,
        treeUri: Uri,
        accountFolder: String = LOCAL_ACCOUNT_FOLDER
    ): BackupFolderSetupResult {
        return try {
            val resolver = context.contentResolver
            val treeRootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val treeRootName = getDocumentDisplayName(resolver, treeUri, treeRootDocId)
                ?: formatTreeDisplayName(treeUri)

            // If user picked Coal-Ledger-Backup directly (e.g. after reinstall), don't nest it twice.
            val backupRootDocId = if (treeRootName.equals(ROOT_FOLDER_NAME, ignoreCase = true)) {
                treeRootDocId
            } else {
                findOrCreateChildDir(resolver, treeUri, treeRootDocId, ROOT_FOLDER_NAME)
                    ?: return BackupFolderSetupResult(
                        success = false,
                        error = "Could not create $ROOT_FOLDER_NAME inside the selected folder."
                    )
            }

            // Ensure account subfolder and its 3 category folders exist.
            val accountDocId = findOrCreateChildDir(resolver, treeUri, backupRootDocId, accountFolder)
                ?: return BackupFolderSetupResult(
                    success = false,
                    error = "Could not create $accountFolder backup folder."
                )
            BackupCategory.values().forEach { category ->
                findOrCreateChildDir(resolver, treeUri, accountDocId, category.folderName)
                    ?: return BackupFolderSetupResult(
                        success = false,
                        error = "Could not create ${category.folderName} subfolder."
                    )
            }

            val friendlyParent = formatTreeDisplayName(treeUri)
            val label = if (treeRootName.equals(ROOT_FOLDER_NAME, ignoreCase = true)) {
                ROOT_FOLDER_NAME
            } else if (friendlyParent.isNotBlank()) {
                "$friendlyParent / $ROOT_FOLDER_NAME"
            } else {
                ROOT_FOLDER_NAME
            }

            val existingBefore = listExternalSnapshots(context, treeUri.toString()).size
            val migrated = migrateInternalBackupsToFolder(context, treeUri.toString())

            BackupFolderSetupResult(
                success = true,
                displayLabel = label,
                existingBackupCount = existingBefore,
                migratedBackupCount = migrated
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize backup folder structure", e)
            BackupFolderSetupResult(
                success = false,
                error = e.localizedMessage ?: "Could not access selected folder."
            )
        }
    }

    /**
     * Copies any backups stored internally (e.g. created while user had skipped folder setup)
     * into the external Coal-Ledger-Backup/<account>/<category>/ folders.
     * Deletes each internal copy only after verifying the external write succeeded.
     */
    fun migrateInternalBackupsToFolder(context: Context, treeUriString: String): Int {
        if (!hasValidFolderPermission(context, treeUriString)) return 0
        val internalFiles = collectInternalBackupFiles(context)
        if (internalFiles.isEmpty()) return 0

        val treeUri = Uri.parse(treeUriString)
        val resolver = context.contentResolver
        val backupRootDocId = resolveBackupRootDocId(resolver, treeUri) ?: return 0
        val touchedCategoryDocs = mutableSetOf<String>()
        var migratedCount = 0

        internalFiles.forEach { (file, fallbackCategory, fallbackAccount) ->
            runCatching {
                val json = file.readText()
                val meta = DataExchangeUtils.peekMetadata(json)
                val targetAccount = when {
                    !meta?.accountUid.isNullOrBlank() ->
                        resolveAccountFolderName(meta?.accountEmail, meta?.accountUid)
                    fallbackAccount.isNotBlank() -> fallbackAccount
                    else -> LOCAL_ACCOUNT_FOLDER
                }
                val accountDocId = findOrCreateChildDir(resolver, treeUri, backupRootDocId, targetAccount)
                    ?: return@runCatching
                val categoryDocId = findOrCreateChildDir(resolver, treeUri, accountDocId, fallbackCategory.folderName)
                    ?: return@runCatching

                val existingNames = listChildDocuments(resolver, treeUri, categoryDocId)
                    .filter { !it.isDirectory }
                    .map { it.displayName }
                    .toSet()

                if (file.name !in existingNames) {
                    val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, categoryDocId)
                    val docUri = DocumentsContract.createDocument(resolver, parentUri, MIME_JSON, file.name)
                        ?: return@runCatching
                    val written = resolver.openOutputStream(docUri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                        out.flush()
                        true
                    } ?: false
                    if (!written) return@runCatching
                    migratedCount++
                }
                touchedCategoryDocs.add(categoryDocId)
                // Only remove the internal file once it is safely present in the external folder.
                file.delete()
            }.onFailure { e ->
                Log.w(TAG, "Failed migrating internal backup ${file.name}", e)
            }
        }

        touchedCategoryDocs.forEach { categoryDocId ->
            cleanupSafCategory(resolver, treeUri, categoryDocId)
        }
        return migratedCount
    }

    fun writeBackup(
        context: Context,
        category: BackupCategory,
        fileName: String,
        json: String,
        treeUriString: String?,
        accountFolder: String = LOCAL_ACCOUNT_FOLDER
    ): BackupWriteResult {
        val safeFileName = if (fileName.endsWith(".json", ignoreCase = true)) fileName else "$fileName.json"
        val safeAccount = accountFolder.trim().ifEmpty { LOCAL_ACCOUNT_FOLDER }

        // Primary: user-selected external backup folder (account-scoped, survives uninstall)
        if (hasValidFolderPermission(context, treeUriString)) {
            val wroteExternal = runCatching {
                val treeUri = Uri.parse(treeUriString!!)
                val resolver = context.contentResolver
                val backupRootDocId = resolveBackupRootDocId(resolver, treeUri)
                    ?: error("Missing backup root folder")
                val accountDocId = findOrCreateChildDir(resolver, treeUri, backupRootDocId, safeAccount)
                    ?: error("Missing account subfolder")
                val categoryDocId = findOrCreateChildDir(resolver, treeUri, accountDocId, category.folderName)
                    ?: error("Missing category subfolder")
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, categoryDocId)
                val docUri = DocumentsContract.createDocument(resolver, parentUri, MIME_JSON, safeFileName)
                    ?: error("Could not create document")
                resolver.openOutputStream(docUri)?.bufferedWriter()?.use { it.write(json) }
                    ?: error("Could not open output stream")
                cleanupSafCategory(resolver, treeUri, categoryDocId)
                true
            }.onFailure { e ->
                Log.w(TAG, "External backup write failed, falling back to internal storage", e)
            }.getOrDefault(false)

            if (wroteExternal) {
                return BackupWriteResult(success = true, isExternal = true, name = safeFileName)
            }
        }

        // Fallback: internal app-private folder (also account-scoped & capped at 5 per category)
        return try {
            val dir = File(File(File(context.filesDir, "backups"), safeAccount), category.folderName)
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, safeFileName)
            file.writeText(json)
            cleanupInternalCategory(dir)
            BackupWriteResult(success = true, isExternal = false, name = safeFileName)
        } catch (e: Exception) {
            Log.e(TAG, "Internal backup write failed", e)
            BackupWriteResult(success = false, isExternal = false)
        }
    }

    fun listSnapshots(context: Context, treeUriString: String?): List<BackupSnapshotItem> {
        val external = if (hasValidFolderPermission(context, treeUriString)) {
            listExternalSnapshots(context, treeUriString!!)
        } else {
            emptyList()
        }
        val externalKeys = external.map { "${it.accountFolder}/${it.category.folderName}/${it.name}" }.toSet()
        val internal = listInternalSnapshots(context).filter {
            "${it.accountFolder}/${it.category.folderName}/${it.name}" !in externalKeys
        }
        return (external + internal).sortedByDescending { it.lastModified }
    }

    fun readSnapshotJson(context: Context, item: BackupSnapshotItem): String {
        return if (item.isExternal) {
            context.contentResolver.openInputStream(item.uri)?.bufferedReader()?.use { it.readText() }
                ?: throw IllegalStateException("Could not open backup file")
        } else {
            File(item.uri.path ?: throw IllegalStateException("Invalid file path")).readText()
        }
    }

    fun copySnapshotToCache(
        context: Context,
        item: BackupSnapshotItem,
        exportFileName: String
    ): File {
        val cacheCopy = File(context.cacheDir, exportFileName)
        val json = readSnapshotJson(context, item)
        cacheCopy.writeText(json)
        return cacheCopy
    }

    fun cleanupInternalBackups(context: Context) {
        try {
            val root = File(context.filesDir, "backups")
            if (!root.exists()) return
            val categoryNames = BackupCategory.values().map { it.folderName }.toSet()

            root.listFiles()?.forEach { child ->
                if (!child.isDirectory) return@forEach
                if (child.name in categoryNames) {
                    cleanupInternalCategory(child)
                } else {
                    BackupCategory.values().forEach { category ->
                        val catDir = File(child, category.folderName)
                        if (catDir.exists() && catDir.isDirectory) {
                            cleanupInternalCategory(catDir)
                        }
                    }
                }
            }

            // Legacy flat files written before subfolder migration
            val legacyFiles = root.listFiles { file ->
                file.isFile && file.name.endsWith(".json")
            } ?: return
            BackupCategory.values().forEach { category ->
                val bucket = legacyFiles.filter { classifyLegacyFileName(it.name) == category }
                val toDelete = selectOldestToDelete(
                    bucket.map { it.absolutePath to it.lastModified() },
                    MAX_BACKUPS_PER_CATEGORY
                ).toSet()
                bucket.filter { it.absolutePath in toDelete }.forEach { it.delete() }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed cleaning internal backups", e)
        }
    }

    fun formatTreeDisplayName(treeUri: Uri): String {
        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val afterColon = docId.substringAfter(":", docId).trim('/')
            afterColon.ifEmpty { "Selected Folder" }
        }.getOrDefault("Selected Folder")
    }

    private fun listExternalSnapshots(context: Context, treeUriString: String): List<BackupSnapshotItem> {
        return try {
            val treeUri = Uri.parse(treeUriString)
            val resolver = context.contentResolver
            val backupRootDocId = resolveBackupRootDocId(resolver, treeUri) ?: return emptyList()
            val results = mutableListOf<BackupSnapshotItem>()
            val categoryByName = BackupCategory.values().associateBy { it.folderName }

            listChildDocuments(resolver, treeUri, backupRootDocId)
                .filter { it.isDirectory }
                .forEach { topDir ->
                    val directCategory = categoryByName[topDir.displayName.lowercase()]
                    if (directCategory != null) {
                        // Legacy flat layout: Coal-Ledger-Backup/<category>/*.json
                        collectExternalCategoryItems(
                            resolver = resolver,
                            treeUri = treeUri,
                            categoryDocId = topDir.docId,
                            category = directCategory,
                            accountFolder = LOCAL_ACCOUNT_FOLDER,
                            into = results
                        )
                    } else {
                        // Account-scoped layout: Coal-Ledger-Backup/<account>/<category>/*.json
                        val accountName = topDir.displayName
                        listChildDocuments(resolver, treeUri, topDir.docId)
                            .filter { it.isDirectory }
                            .forEach { catDir ->
                                val category = categoryByName[catDir.displayName.lowercase()]
                                    ?: return@forEach
                                collectExternalCategoryItems(
                                    resolver = resolver,
                                    treeUri = treeUri,
                                    categoryDocId = catDir.docId,
                                    category = category,
                                    accountFolder = accountName,
                                    into = results
                                )
                            }
                    }
                }
            results.sortedByDescending { it.lastModified }
        } catch (e: Exception) {
            Log.w(TAG, "Failed listing external snapshots", e)
            emptyList()
        }
    }

    private fun collectExternalCategoryItems(
        resolver: ContentResolver,
        treeUri: Uri,
        categoryDocId: String,
        category: BackupCategory,
        accountFolder: String,
        into: MutableList<BackupSnapshotItem>
    ) {
        listChildDocuments(resolver, treeUri, categoryDocId)
            .filter { !it.isDirectory && it.displayName.endsWith(".json", ignoreCase = true) }
            .forEach { doc ->
                val meta = runCatching {
                    resolver.openInputStream(doc.documentUri)?.bufferedReader()?.use {
                        DataExchangeUtils.peekMetadata(it.readText())
                    }
                }.getOrNull()
                into.add(
                    BackupSnapshotItem(
                        id = doc.documentUri.toString(),
                        name = doc.displayName,
                        category = category,
                        lastModified = doc.lastModified,
                        sizeBytes = doc.sizeBytes,
                        uri = doc.documentUri,
                        isExternal = true,
                        accountFolder = accountFolder,
                        accountEmail = meta?.accountEmail?.takeIf { it.isNotBlank() },
                        accountUid = meta?.accountUid?.takeIf { it.isNotBlank() },
                        ownerName = meta?.ownerName?.takeIf { it.isNotBlank() }
                    )
                )
            }
    }

    private fun collectInternalBackupFiles(context: Context): List<Triple<File, BackupCategory, String>> {
        val root = File(context.filesDir, "backups")
        if (!root.exists()) return emptyList()
        val categoryByName = BackupCategory.values().associateBy { it.folderName }
        val results = mutableListOf<Triple<File, BackupCategory, String>>()

        root.listFiles()?.forEach { child ->
            if (child.isFile && child.name.endsWith(".json", ignoreCase = true)) {
                results.add(Triple(child, classifyLegacyFileName(child.name), LOCAL_ACCOUNT_FOLDER))
            } else if (child.isDirectory) {
                val directCategory = categoryByName[child.name.lowercase()]
                if (directCategory != null) {
                    child.listFiles { f -> f.isFile && f.name.endsWith(".json", ignoreCase = true) }
                        ?.forEach { file ->
                            results.add(Triple(file, directCategory, LOCAL_ACCOUNT_FOLDER))
                        }
                } else {
                    val accountFolder = child.name
                    BackupCategory.values().forEach { category ->
                        val catDir = File(child, category.folderName)
                        if (catDir.exists() && catDir.isDirectory) {
                            catDir.listFiles { f -> f.isFile && f.name.endsWith(".json", ignoreCase = true) }
                                ?.forEach { file ->
                                    results.add(Triple(file, category, accountFolder))
                                }
                        }
                    }
                }
            }
        }
        return results
    }

    private fun listInternalSnapshots(context: Context): List<BackupSnapshotItem> {
        return collectInternalBackupFiles(context).map { (file, category, accountFolder) ->
            val meta = runCatching {
                DataExchangeUtils.peekMetadata(file.readText())
            }.getOrNull()
            BackupSnapshotItem(
                id = file.absolutePath,
                name = file.name,
                category = category,
                lastModified = file.lastModified(),
                sizeBytes = file.length(),
                uri = Uri.fromFile(file),
                isExternal = false,
                accountFolder = accountFolder,
                accountEmail = meta?.accountEmail?.takeIf { it.isNotBlank() },
                accountUid = meta?.accountUid?.takeIf { it.isNotBlank() },
                ownerName = meta?.ownerName?.takeIf { it.isNotBlank() }
            )
        }.sortedByDescending { it.lastModified }
    }

    private fun classifyLegacyFileName(name: String): BackupCategory = when {
        name.startsWith("pre_restore_") -> BackupCategory.PRE_RESTORE
        name.startsWith("manual_") -> BackupCategory.MANUAL
        else -> BackupCategory.SCHEDULED
    }

    private fun cleanupInternalCategory(dir: File) {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".json", ignoreCase = true) }
            ?: return
        val toDelete = selectOldestToDelete(
            files.map { it.absolutePath to it.lastModified() },
            MAX_BACKUPS_PER_CATEGORY
        ).toSet()
        files.filter { it.absolutePath in toDelete }.forEach { it.delete() }
    }

    private fun cleanupSafCategory(
        resolver: ContentResolver,
        treeUri: Uri,
        categoryDocId: String
    ) {
        val jsonFiles = listChildDocuments(resolver, treeUri, categoryDocId)
            .filter { !it.isDirectory && it.displayName.endsWith(".json", ignoreCase = true) }
        val toDeleteIds = selectOldestToDelete(
            jsonFiles.map { it.docId to it.lastModified },
            MAX_BACKUPS_PER_CATEGORY
        ).toSet()
        jsonFiles.filter { it.docId in toDeleteIds }.forEach { child ->
            runCatching {
                DocumentsContract.deleteDocument(resolver, child.documentUri)
            }.onFailure { e ->
                Log.w(TAG, "Failed deleting old backup ${child.displayName}", e)
            }
        }
    }

    private fun resolveBackupRootDocId(resolver: ContentResolver, treeUri: Uri): String? {
        val treeRootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val treeRootName = getDocumentDisplayName(resolver, treeUri, treeRootDocId)
        return if (treeRootName.equals(ROOT_FOLDER_NAME, ignoreCase = true)) {
            treeRootDocId
        } else {
            findOrCreateChildDir(resolver, treeUri, treeRootDocId, ROOT_FOLDER_NAME)
        }
    }

    private fun findOrCreateChildDir(
        resolver: ContentResolver,
        treeUri: Uri,
        parentDocId: String,
        targetName: String
    ): String? {
        findChildDir(resolver, treeUri, parentDocId, targetName)?.let { return it }
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        val createdUri = DocumentsContract.createDocument(resolver, parentUri, MIME_DIR, targetName)
            ?: return null
        return DocumentsContract.getDocumentId(createdUri)
    }

    private fun findChildDir(
        resolver: ContentResolver,
        treeUri: Uri,
        parentDocId: String,
        targetName: String
    ): String? {
        return listChildDocuments(resolver, treeUri, parentDocId)
            .firstOrNull { it.isDirectory && it.displayName.equals(targetName, ignoreCase = true) }
            ?.docId
    }

    private data class ChildDocument(
        val docId: String,
        val displayName: String,
        val isDirectory: Boolean,
        val lastModified: Long,
        val sizeBytes: Long,
        val documentUri: Uri
    )

    private fun listChildDocuments(
        resolver: ContentResolver,
        treeUri: Uri,
        parentDocId: String
    ): List<ChildDocument> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE
        )
        val result = mutableListOf<ChildDocument>()
        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            while (cursor.moveToNext()) {
                val docId = if (idIdx >= 0 && !cursor.isNull(idIdx)) cursor.getString(idIdx) else continue
                val name = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) cursor.getString(nameIdx) else ""
                val mime = if (mimeIdx >= 0 && !cursor.isNull(mimeIdx)) cursor.getString(mimeIdx) else ""
                val modified = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                result.add(
                    ChildDocument(
                        docId = docId,
                        displayName = name,
                        isDirectory = mime == MIME_DIR,
                        lastModified = modified,
                        sizeBytes = size,
                        documentUri = docUri
                    )
                )
            }
        }
        return result
    }

    private fun getDocumentDisplayName(
        resolver: ContentResolver,
        treeUri: Uri,
        docId: String
    ): String? {
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        val projection = arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        return runCatching {
            resolver.query(docUri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    private fun documentExists(resolver: ContentResolver, docUri: Uri): Boolean {
        return runCatching {
            resolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                null,
                null,
                null
            )?.use { it.moveToFirst() } ?: false
        }.getOrDefault(false)
    }
}
