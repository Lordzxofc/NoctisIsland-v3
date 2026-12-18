package com.lord.noctisisland.features

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.lord.noctisisland.core.IslandHub
import com.lord.noctisisland.core.MediaInfo
import com.lord.noctisisland.service.NoctisNotificationListener

class IslandMediaController(private val context: Context) : IslandHub.MediaTransportBridge {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val sessionManager =
        context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
    private val listenerComponent = ComponentName(context, NoctisNotificationListener::class.java)

    private var activeController: MediaController? = null
    private var started = false

    private val sessionsChangedListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        mainHandler.post { selectBestController(controllers ?: emptyList()) }
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            pushCurrentMedia()
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            pushCurrentMedia()
        }

        override fun onSessionDestroyed() {
            refreshSessions()
        }
    }

    fun start() {
        if (started) return
        started = true
        IslandHub.mediaBridge = this
        try {
            sessionManager?.addOnActiveSessionsChangedListener(sessionsChangedListener, listenerComponent, mainHandler)
        } catch (_: SecurityException) {
            // Permission not granted yet
        } catch (_: Exception) {
        }
        refreshSessions()
    }

    fun stop() {
        started = false
        if (IslandHub.mediaBridge === this) {
            IslandHub.mediaBridge = null
        }
        try {
            sessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener)
        } catch (_: Exception) {
        }
        unregisterActiveController()
        IslandHub.updateMedia(null)
    }

    fun refreshSessions() {
        val list = try {
            sessionManager?.getActiveSessions(listenerComponent) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        selectBestController(list)
    }

    private fun selectBestController(controllers: List<MediaController>) {
        if (controllers.isEmpty()) {
            unregisterActiveController()
            IslandHub.updateMedia(null)
            return
        }

        val playing = controllers.firstOrNull { isPlayingState(it.playbackState) }
        val chosen = playing ?: controllers.firstOrNull { it.metadata != null } ?: controllers.first()

        if (activeController?.sessionToken != chosen.sessionToken) {
            unregisterActiveController()
            activeController = chosen
            try {
                chosen.registerCallback(controllerCallback, mainHandler)
            } catch (_: Exception) {
            }
        }
        pushCurrentMedia()
    }

    private fun unregisterActiveController() {
        val ctrl = activeController ?: return
        try {
            ctrl.unregisterCallback(controllerCallback)
        } catch (_: Exception) {
        }
        activeController = null
    }

    private fun pushCurrentMedia() {
        val ctrl = activeController
        if (ctrl == null) {
            IslandHub.updateMedia(null)
            return
        }

        val meta = ctrl.metadata
        val pb = ctrl.playbackState
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: ""
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""
        val duration = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val rawArt = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

        val scaledArt = rawArt?.let { scaleDownBitmap(it, 192) }
        val pos = pb?.position ?: 0L
        val isPlaying = isPlayingState(pb)

        if (title.isBlank() && !isPlaying) {
            IslandHub.updateMedia(null)
            return
        }

        IslandHub.updateMedia(
            MediaInfo(
                packageName = ctrl.packageName ?: "",
                title = if (title.isBlank()) "Reproduzindo mídia" else title,
                artist = artist,
                isPlaying = isPlaying,
                positionMs = pos.coerceAtLeast(0L),
                durationMs = duration.coerceAtLeast(0L),
                lastUpdateElapsedMs = SystemClock.elapsedRealtime(),
                albumArt = scaledArt,
                sessionActivity = ctrl.sessionActivity
            )
        )
    }

    private fun isPlayingState(state: PlaybackState?): Boolean {
        val s = state?.state ?: return false
        return s == PlaybackState.STATE_PLAYING || s == PlaybackState.STATE_BUFFERING
    }

    private fun scaleDownBitmap(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxDim && h <= maxDim) return src
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        val nw = (w * ratio).toInt().coerceAtLeast(1)
        val nh = (h * ratio).toInt().coerceAtLeast(1)
        return try {
            Bitmap.createScaledBitmap(src, nw, nh, true)
        } catch (_: Exception) {
            src
        }
    }

    override fun playPause() {
        val ctrl = activeController ?: run {
            refreshSessions()
            activeController
        } ?: return
        try {
            if (isPlayingState(ctrl.playbackState)) {
                ctrl.transportControls.pause()
            } else {
                ctrl.transportControls.play()
            }
        } catch (_: Exception) {
        }
    }

    override fun next() {
        val ctrl = activeController ?: return
        try {
            ctrl.transportControls.skipToNext()
        } catch (_: Exception) {
        }
    }

    override fun previous() {
        val ctrl = activeController ?: return
        try {
            ctrl.transportControls.skipToPrevious()
        } catch (_: Exception) {
        }
    }

    override fun seekTo(positionMs: Long) {
        val ctrl = activeController ?: return
        try {
            ctrl.transportControls.seekTo(positionMs.coerceAtLeast(0L))
        } catch (_: Exception) {
        }
    }
}
