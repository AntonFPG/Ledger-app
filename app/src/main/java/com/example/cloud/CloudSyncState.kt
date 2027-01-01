package com.example.cloud

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class CloudBackupMeta(
    val schemaVersion: Int,
    val borrowerCount: Int,
    val loanCount: Int,
    val installmentCount: Int,
    val auditLogCount: Int,
    val receiptCount: Int,
    val currencyCode: String,
    val lastBackupAtMillis: Long,
)

enum class CloudSyncStatus {
    SIGNED_OUT,
    IDLE,
    SYNCING,
    SYNCED,
    ERROR,
}

data class CloudSyncState(
    val isSignedIn: Boolean = false,
    val userEmail: String? = null,
    val displayName: String? = null,
    val autoSyncEnabled: Boolean = true,
    val status: CloudSyncStatus = CloudSyncStatus.SIGNED_OUT,
    val lastSyncedAtMillis: Long? = null,
    val lastError: String? = null,
    val pendingRestoreMeta: CloudBackupMeta? = null,
)

/**
 * Lightweight in-process signal notifying the main ViewModel when any screen
 * mutates the local Room ledger so debounced cloud auto-sync can run.
 */
object CloudSyncBus {
    private val _mutations = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    val mutations: SharedFlow<Unit> = _mutations.asSharedFlow()

    fun notifyLocalMutation() {
        _mutations.tryEmit(Unit)
    }
}
