package com.calmapps.calmmusic.data

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale

private const val LAST_FM_ENDPOINT = "https://ws.audioscrobbler.com/2.0/"
private const val LAST_FM_AUTH_URL = "https://www.last.fm/api/auth/"

internal fun buildLastFmAuthorizationUrl(apiKey: String, token: String): String =
    "$LAST_FM_AUTH_URL?api_key=$apiKey&token=$token"

/**
 * Last.fm's documented threshold: tracks must be longer than 30 seconds and
 * must have been played for half their duration or four minutes, whichever
 * comes first. A null result means the track is not eligible.
 */
fun lastFmScrobbleThresholdMs(durationMs: Long): Long? {
    if (durationMs <= 30_000L) return null
    return minOf(durationMs / 2L, 4 * 60 * 1000L)
}

/** Stable, case-insensitive key for a Last.fm track identity. */
fun lastFmTrackKey(artist: String, track: String): String =
    "${artist.trim().lowercase(Locale.ROOT)}\u001f${track.trim().lowercase(Locale.ROOT)}"

/** Last.fm returns userloved as "1" or "0" in track.getInfo responses. */
fun isLastFmTrackLovedValue(value: String?): Boolean =
    value == "1" || value.equals("true", ignoreCase = true)

/**
 * Last.fm integration for Media3 playback.
 *
 * User authorization happens in the external browser. The app never asks for
 * a Last.fm password and never embeds a web browser.
 */
class LastFmScrobbler(
    context: Context,
    private val settings: CalmMusicSettingsManager,
) {
    private val appContext = context.applicationContext
    private val client = OkHttpClient()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queuePrefs = appContext.getSharedPreferences("lastfm_pending_scrobbles", Context.MODE_PRIVATE)
    private val queueMutex = Mutex()
    private val trackLoveMutex = Mutex()
    private val checkedTrackLoveKeys = mutableSetOf<String>()
    private val stateLock = Any()

    private val _lovedTrackStatuses = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val lovedTrackStatuses: StateFlow<Map<String, Boolean>> = _lovedTrackStatuses.asStateFlow()

    private val _trackLoveLoading = MutableStateFlow<Set<String>>(emptySet())
    val trackLoveLoading: StateFlow<Set<String>> = _trackLoveLoading.asStateFlow()

    private val _status = MutableStateFlow(
        if (settings.isLastFmConnectedSync()) {
            "Connected as ${settings.getLastFmUsernameSync()}"
        } else {
            "Not connected"
        }
    )
    val status: StateFlow<String> = _status.asStateFlow()

    private var activeTrack: ActiveTrack? = null
    private var isPlaying = false
    private var lastAccountedElapsedMs = SystemClock.elapsedRealtime()
    private var lastQueueFlushElapsedMs = 0L

    private data class ActiveTrack(
        val artist: String,
        val title: String,
        val album: String?,
        var durationMs: Long = 0L,
        var playedMs: Long = 0L,
        var startedAtUnixSeconds: Long? = null,
        var nowPlayingSent: Boolean = false,
        var scrobbleQueued: Boolean = false,
    )

    private data class PendingScrobble(
        val artist: String,
        val track: String,
        val album: String?,
        val timestamp: Long,
        val durationSeconds: Long,
    ) {
        fun toJson(): JSONObject = JSONObject().apply {
            put("artist", artist)
            put("track", track)
            put("album", album ?: JSONObject.NULL)
            put("timestamp", timestamp)
            put("duration", durationSeconds)
        }

        companion object {
            fun fromJson(value: JSONObject): PendingScrobble = PendingScrobble(
                artist = value.getString("artist"),
                track = value.getString("track"),
                album = value.optString("album").takeIf { it.isNotBlank() && it != "null" },
                timestamp = value.getLong("timestamp"),
                durationSeconds = value.optLong("duration", 0L),
            )
        }
    }

    /**
     * Starts the desktop-style authorization handshake and returns a URL to
     * open in the device's external browser.
     */
    suspend fun beginAuthorization(): String = withContext(Dispatchers.IO) {
        try {
            val apiKey = requireCredentials()
            val tokenResponse = callApi("auth.getToken", emptyMap())
            val token = tokenResponse.optString("token").takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Last.fm did not return an authorization token")
            settings.saveLastFmPendingToken(token)
            _status.value = "Approve CalmMusic Albums in the browser, then return here."
            buildLastFmAuthorizationUrl(apiKey, token)
        } catch (error: Exception) {
            _status.value = error.message ?: "Could not start Last.fm authorization."
            throw error
        }
    }

    /**
     * Exchanges the approved temporary token for the user's Last.fm session.
     * Call this after the user approves access in the external browser.
     */
    suspend fun completeAuthorization() = withContext(Dispatchers.IO) {
        try {
            requireCredentials()
            val token = settings.getLastFmPendingTokenSync().takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Start the Last.fm connection first")
            val response = callApi("auth.getSession", mapOf("token" to token))
            val session = response.optJSONObject("session")
                ?: throw IllegalStateException("Last.fm did not return a user session")
            val username = session.optString("name").takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Last.fm did not return a username")
            val sessionKey = session.optString("key").takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Last.fm did not return a session key")
            settings.saveLastFmSession(username, sessionKey)
            settings.setLastFmScrobblingEnabled(true)
            clearTrackLoveCache()
            _status.value = "Connected as $username. Scrobbling is on."
            flushPendingScrobbles()
        } catch (error: Exception) {
            _status.value = error.message ?: "Could not finish Last.fm authorization."
            throw error
        }
    }

    fun disconnect() {
        settings.clearLastFmSession()
        clearTrackLoveCache()
        _status.value = "Disconnected"
    }

    /**
     * Fetches the current user's loved state from Last.fm. Song rows call this
     * when they become visible; the in-memory checked set prevents repeat
     * requests while navigating around the library in the same app session.
     */
    suspend fun refreshTrackLoveStatus(artist: String, track: String) {
        if (!settings.isLastFmConnectedSync()) return
        val validArtist = artist.trim().takeIf { it.isNotEmpty() } ?: return
        val validTrack = track.trim().takeIf { it.isNotEmpty() } ?: return
        val key = lastFmTrackKey(validArtist, validTrack)

        trackLoveMutex.withLock {
            if (key in checkedTrackLoveKeys) return@withLock
            setTrackLoveLoading(key, true)
            try {
                val loved = fetchTrackLovedStatus(validArtist, validTrack)
                checkedTrackLoveKeys += key
                _lovedTrackStatuses.value = _lovedTrackStatuses.value + (key to loved)
            } catch (error: LastFmApiException) {
                if (error.code == 9) {
                    _status.value = "Last.fm session expired. Reconnect your account."
                }
            } catch (_: Exception) {
                // Keep the state unknown so a later visit can retry.
            } finally {
                setTrackLoveLoading(key, false)
            }
        }
    }

    /**
     * Toggles one track only. The new state is applied locally only after
     * Last.fm confirms the authenticated track.love/track.unlove request.
     */
    fun toggleTrackLove(artist: String, track: String) {
        if (!settings.isLastFmConnectedSync()) return
        val validArtist = artist.trim().takeIf { it.isNotEmpty() } ?: return
        val validTrack = track.trim().takeIf { it.isNotEmpty() } ?: return
        val key = lastFmTrackKey(validArtist, validTrack)

        scope.launch {
            trackLoveMutex.withLock {
                val previousStatuses = _lovedTrackStatuses.value
                val hadPreviousStatus = key in previousStatuses
                val wasLoved = previousStatuses[key] == true
                val shouldLove = if (hadPreviousStatus) !wasLoved else true

                // Update the heart immediately. Last.fm's love/unlove methods are
                // idempotent, so an unknown first-tap state can safely start with love.
                checkedTrackLoveKeys += key
                _lovedTrackStatuses.value = previousStatuses + (key to shouldLove)
                setTrackLoveLoading(key, true)
                try {
                    callApi(
                        method = if (shouldLove) "track.love" else "track.unlove",
                        parameters = mapOf(
                            "artist" to validArtist,
                            "track" to validTrack,
                        ),
                        authenticated = true,
                    )
                    _status.value = connectedStatusMessage()
                } catch (error: LastFmApiException) {
                    if (hadPreviousStatus) {
                        _lovedTrackStatuses.value = _lovedTrackStatuses.value + (key to wasLoved)
                    } else {
                        _lovedTrackStatuses.value = _lovedTrackStatuses.value - key
                        checkedTrackLoveKeys.remove(key)
                    }
                    _status.value = when (error.code) {
                        9 -> "Last.fm session expired. Reconnect your account."
                        11, 16, 29 -> "Last.fm is temporarily unavailable. Try again."
                        else -> "Couldn't update this track's loved status: ${error.message}"
                    }
                } catch (error: Exception) {
                    if (hadPreviousStatus) {
                        _lovedTrackStatuses.value = _lovedTrackStatuses.value + (key to wasLoved)
                    } else {
                        _lovedTrackStatuses.value = _lovedTrackStatuses.value - key
                        checkedTrackLoveKeys.remove(key)
                    }
                    _status.value = error.message ?: "Couldn't update this track's loved status."
                } finally {
                    setTrackLoveLoading(key, false)
                }
            }
        }
    }

    private suspend fun fetchTrackLovedStatus(artist: String, track: String): Boolean {
        val username = settings.getLastFmUsernameSync().takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Connect your Last.fm account first.")
        val response = callApi(
            method = "track.getInfo",
            parameters = mapOf(
                "artist" to artist,
                "track" to track,
                "username" to username,
            ),
        )
        val trackInfo = response.optJSONObject("track")
            ?: throw IOException("Last.fm did not return track details.")
        val userLoved = trackInfo.optString("userloved").takeIf { it.isNotBlank() }
            ?: throw IOException("Last.fm did not return this track's loved status.")
        return isLastFmTrackLovedValue(userLoved)
    }

    private fun setTrackLoveLoading(key: String, loading: Boolean) {
        _trackLoveLoading.value = if (loading) {
            _trackLoveLoading.value + key
        } else {
            _trackLoveLoading.value - key
        }
    }

    private fun clearTrackLoveCache() {
        checkedTrackLoveKeys.clear()
        _lovedTrackStatuses.value = emptyMap()
        _trackLoveLoading.value = emptySet()
    }

    private fun connectedStatusMessage(): String {
        val username = settings.getLastFmUsernameSync()
        return if (settings.getLastFmScrobblingEnabledSync()) {
            "Connected as $username. Scrobbling is on."
        } else {
            "Connected as $username."
        }
    }

    fun retryPendingScrobbles() {
        scope.launch { flushPendingScrobbles() }
    }

    fun onScrobblingEnabled() {
        synchronized(stateLock) {
            activeTrack?.nowPlayingSent = false
        }
        sendNowPlayingIfNeeded()
        retryPendingScrobbles()
    }

    fun onTrackChanged(title: String?, artist: String?, album: String?) {
        accountElapsedTime()
        queueEligibleCurrentTrack()

        val validTitle = title?.trim()?.takeIf { it.isNotEmpty() && !it.equals("Unknown Title", true) }
        val validArtist = artist?.trim()?.takeIf { it.isNotEmpty() && !it.equals("Unknown Artist", true) }
        synchronized(stateLock) {
            activeTrack = if (validTitle != null && validArtist != null) {
                ActiveTrack(
                    artist = validArtist,
                    title = validTitle,
                    album = album?.trim()?.takeIf { it.isNotEmpty() },
                )
            } else {
                null
            }
            lastAccountedElapsedMs = SystemClock.elapsedRealtime()
            if (isPlaying) startCurrentTrackLocked()
        }
        sendNowPlayingIfNeeded()
    }

    fun onTrackDurationChanged(durationMs: Long) {
        accountElapsedTime()
        synchronized(stateLock) {
            if (durationMs > 0L) {
                activeTrack?.durationMs = durationMs
            }
        }
        queueEligibleCurrentTrack()
    }

    fun onPlaybackChanged(playing: Boolean) {
        accountElapsedTime()
        synchronized(stateLock) {
            isPlaying = playing
            lastAccountedElapsedMs = SystemClock.elapsedRealtime()
            if (playing) startCurrentTrackLocked()
        }
        if (playing) sendNowPlayingIfNeeded()
        queueEligibleCurrentTrack()
    }

    /** Called periodically by PlaybackService while Media3 is playing. */
    fun onPlaybackTick() {
        accountElapsedTime()
        queueEligibleCurrentTrack()

        val now = SystemClock.elapsedRealtime()
        val shouldFlush = synchronized(stateLock) {
            if (now - lastQueueFlushElapsedMs >= 30_000L) {
                lastQueueFlushElapsedMs = now
                true
            } else {
                false
            }
        }
        if (shouldFlush) scope.launch { flushPendingScrobbles() }
    }

    private fun startCurrentTrackLocked() {
        val current = activeTrack ?: return
        if (current.startedAtUnixSeconds == null) {
            current.startedAtUnixSeconds = System.currentTimeMillis() / 1000L
        }
    }

    private fun accountElapsedTime() {
        synchronized(stateLock) {
            val now = SystemClock.elapsedRealtime()
            if (isPlaying && activeTrack?.startedAtUnixSeconds != null) {
                activeTrack?.playedMs = (activeTrack?.playedMs ?: 0L) +
                    (now - lastAccountedElapsedMs).coerceAtLeast(0L)
            }
            lastAccountedElapsedMs = now
        }
    }

    private fun queueEligibleCurrentTrack() {
        if (!settings.getLastFmScrobblingEnabledSync() ||
            !settings.isLastFmConnectedSync()
        ) return
        val payload = synchronized(stateLock) {
            val current = activeTrack ?: return
            if (current.scrobbleQueued || current.startedAtUnixSeconds == null) return
            val threshold = lastFmScrobbleThresholdMs(current.durationMs) ?: return
            if (current.playedMs < threshold) return
            current.scrobbleQueued = true
            PendingScrobble(
                artist = current.artist,
                track = current.title,
                album = current.album,
                timestamp = current.startedAtUnixSeconds!!,
                durationSeconds = current.durationMs / 1000L,
            )
        }
        scope.launch {
            enqueuePending(payload)
            flushPendingScrobbles()
        }
    }

    private fun sendNowPlayingIfNeeded() {
        if (!settings.getLastFmScrobblingEnabledSync() ||
            !settings.isLastFmConnectedSync()
        ) return
        val track = synchronized(stateLock) {
            val current = activeTrack ?: return
            if (!isPlaying || current.nowPlayingSent || current.startedAtUnixSeconds == null) return
            current.nowPlayingSent = true
            current
        }
        scope.launch {
            try {
                val params = mutableMapOf(
                    "artist" to track.artist,
                    "track" to track.title,
                )
                track.album?.let { params["album"] = it }
                if (track.durationMs > 0L) params["duration"] = (track.durationMs / 1000L).toString()
                callApi("track.updateNowPlaying", params, authenticated = true)
            } catch (error: Exception) {
                // Last.fm explicitly says failed Now Playing requests should not be retried.
                _status.value = "Connected, but Last.fm Now Playing could not be updated."
            }
        }
    }

    private suspend fun enqueuePending(scrobble: PendingScrobble) {
        queueMutex.withLock {
            val pending = readPending()
            pending += scrobble
            savePending(pending.takeLast(200))
        }
    }

    private suspend fun flushPendingScrobbles() {
        if (!settings.isLastFmConnectedSync()) return

        queueMutex.withLock {
            var pending: List<PendingScrobble> = readPending()
            while (pending.isNotEmpty()) {
                try {
                    val first = pending.first()
                    val params = mutableMapOf(
                        "artist" to first.artist,
                        "track" to first.track,
                        "timestamp" to first.timestamp.toString(),
                        "duration" to first.durationSeconds.toString(),
                    )
                    first.album?.let { params["album"] = it }
                    callApi("track.scrobble", params, authenticated = true)
                    pending = pending.drop(1)
                    savePending(pending)
                } catch (error: LastFmApiException) {
                    when (error.code) {
                        9 -> _status.value = "Last.fm session expired. Reconnect your account."
                        11, 16, 29 -> _status.value = "Last.fm is temporarily unavailable. Scrobbles are queued."
                        else -> {
                            // Invalid submissions are discarded rather than retried forever.
                            pending = pending.drop(1)
                            savePending(pending)
                            continue
                        }
                    }
                    return
                } catch (_: IOException) {
                    _status.value = "Waiting for a network connection. Scrobbles are queued."
                    return
                } catch (_: Exception) {
                    _status.value = "Last.fm submission failed. Remaining scrobbles are queued."
                    return
                }
            }
            if (settings.isLastFmConnectedSync()) {
                _status.value = "Connected as ${settings.getLastFmUsernameSync()}. Scrobbling is on."
            }
        }
    }

    private fun readPending(): MutableList<PendingScrobble> {
        val raw = queuePrefs.getString(KEY_PENDING, null) ?: return mutableListOf()
        return try {
            val array = JSONArray(raw)
            MutableList(array.length()) { index -> PendingScrobble.fromJson(array.getJSONObject(index)) }
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    private fun savePending(pending: List<PendingScrobble>) {
        val array = JSONArray()
        pending.forEach { array.put(it.toJson()) }
        queuePrefs.edit().putString(KEY_PENDING, array.toString()).apply()
    }

    private fun requireCredentials(): String {
        val key = settings.getLastFmApiKeySync()
        val secret = settings.getLastFmApiSecretSync()
        require(key.isNotBlank() && secret.isNotBlank()) {
            "Enter and save your Last.fm API key and shared secret first."
        }
        return key
    }

    private suspend fun callApi(
        method: String,
        parameters: Map<String, String>,
        authenticated: Boolean = false,
    ): JSONObject = withContext(Dispatchers.IO) {
        val apiKey = requireCredentials()
        val secret = settings.getLastFmApiSecretSync()
        val values = parameters.toMutableMap().apply {
            put("method", method)
            put("api_key", apiKey)
            if (authenticated) {
                val sessionKey = settings.getLastFmSessionKeySync()
                require(sessionKey.isNotBlank()) { "Connect your Last.fm account first." }
                put("sk", sessionKey)
            }
        }
        val signature = createApiSignature(values, secret)
        val body = FormBody.Builder().apply {
            values.forEach { (key, value) -> add(key, value) }
            add("api_sig", signature)
            add("format", "json")
        }.build()
        val request = Request.Builder()
            .url(LAST_FM_ENDPOINT)
            .header("User-Agent", "CalmMusicAlbums/1.0 (Android)")
            .post(body)
            .build()

        client.newCall(request).execute().use { response ->
            val responseText = response.body?.string().orEmpty()
            val json = try {
                JSONObject(responseText)
            } catch (_: Exception) {
                if (!response.isSuccessful) {
                    throw IOException("Last.fm returned HTTP ${response.code}")
                }
                throw IOException("Last.fm returned an unreadable response")
            }
            val result = json.optJSONObject("lfm") ?: json
            val errorCode = result.optInt("error", json.optInt("error", 0))
            val errorMessage = result.optString(
                "message",
                json.optString("message", "Last.fm request failed"),
            )
            val status = result.optString(
                "status",
                result.optJSONObject("@attr")?.optString("status").orEmpty(),
            )
            if (errorCode != 0 || status.equals("failed", ignoreCase = true)) {
                throw LastFmApiException(errorCode, errorMessage)
            }
            if (!response.isSuccessful) {
                throw IOException("Last.fm returned HTTP ${response.code}")
            }
            result
        }
    }

    private fun createApiSignature(values: Map<String, String>, secret: String): String {
        val signatureSource = values.toSortedMap().entries.joinToString(separator = "") { (key, value) ->
            "$key$value"
        } + secret
        val digest = MessageDigest.getInstance("MD5")
            .digest(signatureSource.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private class LastFmApiException(
        val code: Int,
        message: String,
    ) : Exception(message)

    companion object {
        private const val KEY_PENDING = "pending_scrobbles"
    }
}
