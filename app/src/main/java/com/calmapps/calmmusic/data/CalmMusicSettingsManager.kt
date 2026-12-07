package com.calmapps.calmmusic.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class CalmMusicSettingsManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _includeLocalMusic = MutableStateFlow(getIncludeLocalMusicSync())
    val includeLocalMusic: StateFlow<Boolean> = _includeLocalMusic.asStateFlow()

    private val _localMusicFolders = MutableStateFlow(getLocalMusicFoldersSync())
    val localMusicFolders: StateFlow<Set<String>> = _localMusicFolders.asStateFlow()

    private val _streamingProvider = MutableStateFlow(getStreamingProviderSync())
    val streamingProvider: StateFlow<StreamingProvider> = _streamingProvider.asStateFlow()

    private val _completeAlbumsWithYouTube = MutableStateFlow(getCompleteAlbumsWithYouTubeSync())
    val completeAlbumsWithYouTube: StateFlow<Boolean> = _completeAlbumsWithYouTube.asStateFlow()

    private val _lastFmApiKey = MutableStateFlow(getLastFmApiKeySync())
    val lastFmApiKey: StateFlow<String> = _lastFmApiKey.asStateFlow()

    private val _lastFmApiSecret = MutableStateFlow(getLastFmApiSecretSync())
    val lastFmApiSecret: StateFlow<String> = _lastFmApiSecret.asStateFlow()

    private val _lastFmUsername = MutableStateFlow(getLastFmUsernameSync())
    val lastFmUsername: StateFlow<String> = _lastFmUsername.asStateFlow()

    private val _lastFmConnected = MutableStateFlow(isLastFmConnectedSync())
    val lastFmConnected: StateFlow<Boolean> = _lastFmConnected.asStateFlow()

    private val _lastFmAuthorizationPending = MutableStateFlow(getLastFmPendingTokenSync().isNotBlank())
    val lastFmAuthorizationPending: StateFlow<Boolean> = _lastFmAuthorizationPending.asStateFlow()

    private val _lastFmScrobblingEnabled = MutableStateFlow(getLastFmScrobblingEnabledSync())
    val lastFmScrobblingEnabled: StateFlow<Boolean> = _lastFmScrobblingEnabled.asStateFlow()

    fun getLastFmApiKeySync(): String = prefs.getString(KEY_LAST_FM_API_KEY, "") ?: ""

    fun getLastFmApiSecretSync(): String = prefs.getString(KEY_LAST_FM_API_SECRET, "") ?: ""

    fun getLastFmSessionKeySync(): String = prefs.getString(KEY_LAST_FM_SESSION_KEY, "") ?: ""

    fun getLastFmUsernameSync(): String = prefs.getString(KEY_LAST_FM_USERNAME, "") ?: ""

    fun getLastFmPendingTokenSync(): String = prefs.getString(KEY_LAST_FM_PENDING_TOKEN, "") ?: ""

    fun isLastFmConnectedSync(): Boolean = getLastFmSessionKeySync().isNotBlank()

    fun getLastFmScrobblingEnabledSync(): Boolean =
        prefs.getBoolean(KEY_LAST_FM_SCROBBLING_ENABLED, false) && isLastFmConnectedSync()

    fun saveLastFmApiCredentials(apiKey: String, apiSecret: String) {
        val key = apiKey.trim()
        val secret = apiSecret.trim()
        val credentialsChanged = key != getLastFmApiKeySync() || secret != getLastFmApiSecretSync()
        prefs.edit {
            putString(KEY_LAST_FM_API_KEY, key)
            putString(KEY_LAST_FM_API_SECRET, secret)
            if (credentialsChanged) {
                remove(KEY_LAST_FM_PENDING_TOKEN)
                remove(KEY_LAST_FM_SESSION_KEY)
                remove(KEY_LAST_FM_USERNAME)
                putBoolean(KEY_LAST_FM_SCROBBLING_ENABLED, false)
            }
        }
        _lastFmApiKey.value = key
        _lastFmApiSecret.value = secret
        if (credentialsChanged) {
            _lastFmConnected.value = false
            _lastFmUsername.value = ""
            _lastFmAuthorizationPending.value = false
            _lastFmScrobblingEnabled.value = false
        }
    }

    fun saveLastFmPendingToken(token: String) {
        prefs.edit { putString(KEY_LAST_FM_PENDING_TOKEN, token) }
        _lastFmAuthorizationPending.value = token.isNotBlank()
    }

    fun saveLastFmSession(username: String, sessionKey: String) {
        prefs.edit {
            putString(KEY_LAST_FM_USERNAME, username)
            putString(KEY_LAST_FM_SESSION_KEY, sessionKey)
            remove(KEY_LAST_FM_PENDING_TOKEN)
        }
        _lastFmUsername.value = username
        _lastFmConnected.value = sessionKey.isNotBlank()
        _lastFmAuthorizationPending.value = false
        if (sessionKey.isBlank()) {
            _lastFmScrobblingEnabled.value = false
        }
    }

    fun clearLastFmSession() {
        prefs.edit {
            remove(KEY_LAST_FM_SESSION_KEY)
            remove(KEY_LAST_FM_USERNAME)
            remove(KEY_LAST_FM_PENDING_TOKEN)
            putBoolean(KEY_LAST_FM_SCROBBLING_ENABLED, false)
        }
        _lastFmUsername.value = ""
        _lastFmConnected.value = false
        _lastFmAuthorizationPending.value = false
        _lastFmScrobblingEnabled.value = false
    }

    fun setLastFmScrobblingEnabled(enabled: Boolean) {
        val effective = enabled && isLastFmConnectedSync()
        prefs.edit { putBoolean(KEY_LAST_FM_SCROBBLING_ENABLED, effective) }
        _lastFmScrobblingEnabled.value = effective
    }

    fun getLastAppleMusicSyncMillis(): Long {
        return prefs.getLong(KEY_LAST_APPLE_MUSIC_SYNC_MILLIS, 0L)
    }

    fun updateLastAppleMusicSyncMillis(value: Long) {
        prefs.edit { putLong(KEY_LAST_APPLE_MUSIC_SYNC_MILLIS, value) }
    }

    fun getLastLocalLibraryScanMillis(): Long {
        return prefs.getLong(KEY_LAST_LOCAL_LIBRARY_SCAN_MILLIS, 0L)
    }

    fun updateLastLocalLibraryScanMillis(value: Long) {
        prefs.edit { putLong(KEY_LAST_LOCAL_LIBRARY_SCAN_MILLIS, value) }
    }

    fun setIncludeLocalMusic(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_INCLUDE_LOCAL_MUSIC, enabled) }
        _includeLocalMusic.value = enabled
    }

    private fun getIncludeLocalMusicSync(): Boolean {
        return prefs.getBoolean(KEY_INCLUDE_LOCAL_MUSIC, false)
    }

    fun addLocalMusicFolder(uri: String) {
        val current = getLocalMusicFoldersSync().toMutableSet()
        if (current.add(uri)) {
            prefs.edit { putStringSet(KEY_LOCAL_MUSIC_FOLDERS, current) }
            _localMusicFolders.value = current
        }
    }

    fun removeLocalMusicFolder(uri: String) {
        val current = getLocalMusicFoldersSync().toMutableSet()
        if (current.remove(uri)) {
            prefs.edit { putStringSet(KEY_LOCAL_MUSIC_FOLDERS, current) }
            _localMusicFolders.value = current
        }
    }

    fun getLocalMusicFoldersSync(): Set<String> {
        return prefs.getStringSet(KEY_LOCAL_MUSIC_FOLDERS, emptySet()) ?: emptySet()
    }

    private fun getStreamingProviderSync(): StreamingProvider {
        val raw = prefs.getString(KEY_STREAMING_PROVIDER, null)
        return StreamingProvider.fromStored(raw)
    }

    fun setStreamingProvider(provider: StreamingProvider) {
        prefs.edit { putString(KEY_STREAMING_PROVIDER, StreamingProvider.toStored(provider)) }
        _streamingProvider.value = provider
    }

    fun getCompleteAlbumsWithYouTubeSync(): Boolean {
        return prefs.getBoolean(KEY_COMPLETE_ALBUMS_WITH_YOUTUBE, false)
    }

    fun setCompleteAlbumsWithYouTube(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_COMPLETE_ALBUMS_WITH_YOUTUBE, enabled) }
        _completeAlbumsWithYouTube.value = enabled
    }

    // Permissions onboarding
    fun hasCompletedPermissionsOnboarding(): Boolean {
        return prefs.getBoolean(KEY_HAS_COMPLETED_PERMISSIONS_ONBOARDING, false)
    }

    fun setHasCompletedPermissionsOnboarding(completed: Boolean) {
        prefs.edit { putBoolean(KEY_HAS_COMPLETED_PERMISSIONS_ONBOARDING, completed) }
    }

    companion object {
        private const val PREFS_NAME = "calmmusic_settings"
        private const val KEY_INCLUDE_LOCAL_MUSIC = "include_local_music"
        private const val KEY_LOCAL_MUSIC_FOLDERS = "local_music_folders"
        private const val KEY_LAST_APPLE_MUSIC_SYNC_MILLIS = "last_apple_music_sync_millis"
        private const val KEY_LAST_LOCAL_LIBRARY_SCAN_MILLIS = "last_local_library_scan_millis"
        private const val KEY_HAS_COMPLETED_PERMISSIONS_ONBOARDING = "has_completed_permissions_onboarding"
        private const val KEY_STREAMING_PROVIDER = "streaming_provider"
        private const val KEY_COMPLETE_ALBUMS_WITH_YOUTUBE = "complete_albums_with_youtube"
        private const val KEY_LAST_FM_API_KEY = "last_fm_api_key"
        private const val KEY_LAST_FM_API_SECRET = "last_fm_api_secret"
        private const val KEY_LAST_FM_SESSION_KEY = "last_fm_session_key"
        private const val KEY_LAST_FM_USERNAME = "last_fm_username"
        private const val KEY_LAST_FM_PENDING_TOKEN = "last_fm_pending_token"
        private const val KEY_LAST_FM_SCROBBLING_ENABLED = "last_fm_scrobbling_enabled"
    }
}