package com.example.data.drive

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.driveBridgeConfigDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "drive_bridge_config"
)

data class ResolvedDriveBridgeConfig(
    val bridgeUrl: String,
    val uploadToken: String,
    val isCustomOverride: Boolean
) {
    val isBridgeConfigured: Boolean
        get() = GoogleDriveImageService.isAutoUploadBridgeConfigured(bridgeUrl)

    val isUploadTokenConfigured: Boolean
        get() = GoogleDriveImageService.normalizeUploadToken(uploadToken).isNotBlank()
}

/**
 * App-private Preferences DataStore for runtime reconfiguration of `DRIVE_UPLOAD_BRIDGE_URL`
 * and `DRIVE_UPLOAD_TOKEN`. Falls back automatically to AI Studio Secrets (`BuildConfig`)
 * when no custom override has been saved.
 */
object DriveBridgePreferencesStore {

    private val KEY_HAS_CUSTOM_CONFIG = booleanPreferencesKey("has_custom_bridge_config")
    private val KEY_BRIDGE_URL = stringPreferencesKey("drive_upload_bridge_url")
    private val KEY_UPLOAD_TOKEN = stringPreferencesKey("drive_upload_token")

    fun defaultBuildConfig(): ResolvedDriveBridgeConfig = ResolvedDriveBridgeConfig(
        bridgeUrl = GoogleDriveImageService.validateAppsScriptBridgeUrl(
            BuildConfig.DRIVE_UPLOAD_BRIDGE_URL
        ).getOrDefault(""),
        uploadToken = GoogleDriveImageService.normalizeUploadToken(
            BuildConfig.DRIVE_UPLOAD_TOKEN
        ),
        isCustomOverride = false
    )

    fun observeResolvedConfig(context: Context): Flow<ResolvedDriveBridgeConfig> {
        val appContext = context.applicationContext
        return appContext.driveBridgeConfigDataStore.data.map { prefs ->
            resolveFromPreferences(prefs)
        }
    }

    suspend fun readResolvedConfig(context: Context): ResolvedDriveBridgeConfig {
        val prefs = context.applicationContext.driveBridgeConfigDataStore.data.first()
        return resolveFromPreferences(prefs)
    }

    suspend fun saveCustomConfig(
        context: Context,
        rawBridgeUrl: String,
        rawUploadToken: String
    ): Result<ResolvedDriveBridgeConfig> {
        val validatedUrl = GoogleDriveImageService.validateAppsScriptBridgeUrl(rawBridgeUrl)
            .getOrElse { return Result.failure(it) }
        val normalizedToken = GoogleDriveImageService.normalizeUploadToken(rawUploadToken)
        if (normalizedToken.length > 256) {
            return Result.failure(
                IllegalArgumentException("DRIVE_UPLOAD_TOKEN không được vượt quá 256 ký tự.")
            )
        }

        context.applicationContext.driveBridgeConfigDataStore.edit { prefs ->
            prefs[KEY_HAS_CUSTOM_CONFIG] = true
            prefs[KEY_BRIDGE_URL] = validatedUrl
            prefs[KEY_UPLOAD_TOKEN] = normalizedToken
        }

        return Result.success(
            ResolvedDriveBridgeConfig(
                bridgeUrl = validatedUrl,
                uploadToken = normalizedToken,
                isCustomOverride = true
            )
        )
    }

    suspend fun resetToBuildDefaults(context: Context): ResolvedDriveBridgeConfig {
        context.applicationContext.driveBridgeConfigDataStore.edit { prefs ->
            prefs.remove(KEY_HAS_CUSTOM_CONFIG)
            prefs.remove(KEY_BRIDGE_URL)
            prefs.remove(KEY_UPLOAD_TOKEN)
        }
        return defaultBuildConfig()
    }

    internal fun resolveValues(
        hasCustomOverride: Boolean,
        customBridgeUrl: String?,
        customUploadToken: String?,
        buildBridgeUrl: String = BuildConfig.DRIVE_UPLOAD_BRIDGE_URL,
        buildUploadToken: String = BuildConfig.DRIVE_UPLOAD_TOKEN
    ): ResolvedDriveBridgeConfig {
        if (hasCustomOverride) {
            val safeCustomUrl = GoogleDriveImageService.validateAppsScriptBridgeUrl(
                customBridgeUrl.orEmpty()
            ).getOrDefault("")
            return ResolvedDriveBridgeConfig(
                bridgeUrl = safeCustomUrl,
                uploadToken = GoogleDriveImageService.normalizeUploadToken(customUploadToken.orEmpty()),
                isCustomOverride = true
            )
        }
        val safeBuildUrl = GoogleDriveImageService.validateAppsScriptBridgeUrl(buildBridgeUrl)
            .getOrDefault("")
        return ResolvedDriveBridgeConfig(
            bridgeUrl = safeBuildUrl,
            uploadToken = GoogleDriveImageService.normalizeUploadToken(buildUploadToken),
            isCustomOverride = false
        )
    }

    private fun resolveFromPreferences(prefs: Preferences): ResolvedDriveBridgeConfig =
        resolveValues(
            hasCustomOverride = prefs[KEY_HAS_CUSTOM_CONFIG] == true,
            customBridgeUrl = prefs[KEY_BRIDGE_URL],
            customUploadToken = prefs[KEY_UPLOAD_TOKEN]
        )
}
