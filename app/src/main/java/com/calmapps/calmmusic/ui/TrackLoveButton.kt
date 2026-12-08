package com.calmapps.calmmusic.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.calmapps.calmmusic.CalmMusic
import com.calmapps.calmmusic.data.lastFmTrackKey
import com.mudita.mmd.components.progress_indicator.CircularProgressIndicatorMMD

/**
 * Per-track Last.fm Love/Unlove control. The state is read from Last.fm for
 * the connected account and changes only after a successful API response.
 */
@Composable
fun TrackLoveButton(
    artist: String,
    track: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val app = context.applicationContext as? CalmMusic ?: return
    val connectedState = app.settingsManager.lastFmConnected.collectAsState()
    val lovedState = app.lastFmScrobbler.lovedTrackStatuses.collectAsState()
    val loadingState = app.lastFmScrobbler.trackLoveLoading.collectAsState()

    val connected = connectedState.value
    val key = lastFmTrackKey(artist, track)
    val isLoved = lovedState.value[key] == true
    val isLoading = key in loadingState.value

    LaunchedEffect(connected, key) {
        if (connected && artist.isNotBlank() && track.isNotBlank()) {
            app.lastFmScrobbler.refreshTrackLoveStatus(artist, track)
        }
    }

    if (!connected || artist.isBlank() || track.isBlank()) return

    IconButton(
        onClick = { app.lastFmScrobbler.toggleTrackLove(artist, track) },
        enabled = !isLoading,
        modifier = modifier,
    ) {
        if (isLoading) {
            CircularProgressIndicatorMMD(
                modifier = Modifier.size(22.dp),
                color = MaterialTheme.colorScheme.primary,
            )
        } else {
            Icon(
                imageVector = if (isLoved) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = if (isLoved) "Unlove on Last.fm" else "Love on Last.fm",
                tint = if (isLoved) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
