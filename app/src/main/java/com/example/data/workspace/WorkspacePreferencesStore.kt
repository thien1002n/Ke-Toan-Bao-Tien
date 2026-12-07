package com.example.data.workspace

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.workspacePreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "workspace_preferences"
)

/**
 * Per-user Jetpack DataStore persistence for the user's preferred default accounting workspace.
 * Keyed by signed-in Firebase UID so multiple Google accounts on the same device never collide.
 */
object WorkspacePreferencesStore {

    private fun defaultWorkspaceKey(userId: String): Preferences.Key<String> =
        stringPreferencesKey("default_workspace_owner_${userId.trim()}")

    fun observeDefaultWorkspaceOwnerId(context: Context, userId: String): Flow<String> {
        val cleanUserId = userId.trim()
        if (cleanUserId.isBlank()) return kotlinx.coroutines.flow.flowOf("")
        val key = defaultWorkspaceKey(cleanUserId)
        return context.applicationContext.workspacePreferencesDataStore.data.map { prefs ->
            normalizeStoredOwnerId(prefs[key], cleanUserId)
        }
    }

    suspend fun readDefaultWorkspaceOwnerId(context: Context, userId: String): String {
        val cleanUserId = userId.trim()
        if (cleanUserId.isBlank()) return ""
        val prefs = context.applicationContext.workspacePreferencesDataStore.data.first()
        return normalizeStoredOwnerId(prefs[defaultWorkspaceKey(cleanUserId)], cleanUserId)
    }

    /**
     * Persists [targetOwnerId] as the default workspace for [userId].
     * Passing blank or [userId] resets the default back to the user's own workspace.
     */
    suspend fun setDefaultWorkspaceOwnerId(
        context: Context,
        userId: String,
        targetOwnerId: String
    ): String {
        val cleanUserId = userId.trim()
        if (cleanUserId.isBlank()) return ""
        val resolved = normalizeStoredOwnerId(targetOwnerId, cleanUserId)
        val key = defaultWorkspaceKey(cleanUserId)
        context.applicationContext.workspacePreferencesDataStore.edit { prefs ->
            if (resolved == cleanUserId) {
                prefs.remove(key)
            } else {
                prefs[key] = resolved
            }
        }
        return resolved
    }

    suspend fun clearDefaultWorkspaceIfMatching(
        context: Context,
        userId: String,
        revokedOwnerId: String
    ) {
        val cleanUserId = userId.trim()
        val cleanRevoked = revokedOwnerId.trim()
        if (cleanUserId.isBlank() || cleanRevoked.isBlank()) return
        val key = defaultWorkspaceKey(cleanUserId)
        context.applicationContext.workspacePreferencesDataStore.edit { prefs ->
            if (prefs[key]?.trim() == cleanRevoked) {
                prefs.remove(key)
            }
        }
    }

    /**
     * Pure helper: returns [storedOwnerId] if non-blank and different from [ownUserId],
     * otherwise returns [ownUserId].
     */
    internal fun normalizeStoredOwnerId(storedOwnerId: String?, ownUserId: String): String {
        val trimmed = storedOwnerId?.trim().orEmpty()
        return if (trimmed.isBlank() || trimmed == ownUserId) ownUserId else trimmed
    }

    /**
     * Pure helper: validates that a saved default linked workspace is still active in the user's
     * incoming links, falling back safely to [ownUserId] if revoked or left.
     */
    internal fun resolveEffectiveDefaultOwnerId(
        savedDefaultOwnerId: String?,
        ownUserId: String,
        activeIncomingOwnerIds: Set<String>
    ): String {
        val candidate = normalizeStoredOwnerId(savedDefaultOwnerId, ownUserId)
        return if (candidate == ownUserId || candidate in activeIncomingOwnerIds) {
            candidate
        } else {
            ownUserId
        }
    }
}
