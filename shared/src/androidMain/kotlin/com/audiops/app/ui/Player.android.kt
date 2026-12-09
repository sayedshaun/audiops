package com.audiops.app.ui

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**
 * Controls the app's media session (`PlaybackService` in the app module, which owns the ExoPlayer),
 * so playback shows in the notification shade and survives leaving the screen, or the Activity, that
 * started it. Commands given before the controller connects run once it does.
 */
private class AndroidAudioPlayer(context: Context) : AudioPlayer {
    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()
    private val scope = MainScope()
    private var controller: MediaController? = null
    private val pending = mutableListOf<(MediaController) -> Unit>()
    private var ticker: Job? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED) && player.playbackState == Player.STATE_ENDED) {
                // Like before: at the end, rewind and wait for Play.
                player.pause()
                player.seekTo(0)
            }
            sync()
        }
    }

    private val future = MediaController.Builder(
        context,
        SessionToken(context, ComponentName(context.packageName, PLAYBACK_SERVICE)),
    ).buildAsync()

    init {
        future.addListener({
            val connected = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller = connected
            connected.addListener(listener)
            pending.forEach { it(connected) }
            pending.clear()
            sync()
        }, ContextCompat.getMainExecutor(context))
    }

    private fun withController(command: (MediaController) -> Unit) {
        controller?.let(command) ?: pending.add(command)
    }

    override fun toggle(id: String, title: String, subtitle: String) = withController { c ->
        val loaded = c.currentMediaItem?.mediaId == id && c.playerError == null && c.playbackState != Player.STATE_IDLE
        when {
            loaded && c.playWhenReady -> c.pause()

            loaded -> c.play()

            else -> {
                val item = MediaItem.Builder()
                    .setMediaId(id)
                    .setUri(if (id.startsWith("/")) Uri.fromFile(File(id)) else id.toUri())
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(title)
                            .setArtist(subtitle.ifEmpty { null })
                            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                            .build(),
                    )
                    .build()
                c.setMediaItem(item)
                c.prepare()
                c.play()
            }
        }
    }

    override fun seek(fraction: Float) = withController { c ->
        val duration = c.duration
        if (duration == C.TIME_UNSET || duration <= 0) return@withController
        c.seekTo((fraction.coerceIn(0f, 1f) * duration).toLong())
        sync()
    }

    override fun stop() = withController { c ->
        c.stop()
        c.clearMediaItems()
    }

    /** Copies the session's state, and polls the position while audio plays. */
    private fun sync() {
        val c = controller ?: return
        val id = c.currentMediaItem?.mediaId
        val duration = c.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0
        val playing = id != null && c.playWhenReady && c.playerError == null && c.playbackState != Player.STATE_ENDED
        _state.value = PlayerState(
            id = id,
            playing = playing,
            positionMs = if (id == null) 0 else c.currentPosition.coerceAtLeast(0),
            durationMs = duration,
            failed = id != null && c.playerError != null,
        )
        if (playing) {
            if (ticker?.isActive != true) {
                ticker = scope.launch {
                    while (isActive) {
                        delay(TICK_MS)
                        sync()
                    }
                }
            }
        } else {
            ticker?.cancel()
            ticker = null
        }
    }

    /** Disconnects from the session; audio that is playing goes on, controlled from its notification. */
    fun dispose() {
        scope.cancel()
        pending.clear()
        controller?.removeListener(listener)
        MediaController.releaseFuture(future)
        controller = null
    }

    private companion object {
        /** In the app module, so it can use the app's notification icon. */
        const val PLAYBACK_SERVICE = "com.audiops.app.PlaybackService"
        const val TICK_MS = 100L
    }
}

@Composable
actual fun rememberAudioPlayer(): AudioPlayer {
    val context = LocalContext.current.applicationContext
    val player = remember { AndroidAudioPlayer(context) }
    DisposableEffect(player) { onDispose { player.dispose() } }
    return player
}
