package cz.recapp.ui.notes

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import cz.recapp.R
import kotlinx.coroutines.delay
import java.io.File

class AudioPlayerState(private val player: ExoPlayer) {
    var isPlaying by mutableStateOf(false)
        private set
    var positionSeconds by mutableFloatStateOf(0f)
        private set
    var durationSeconds by mutableFloatStateOf(0f)
        private set

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
        }
    }

    init {
        player.addListener(listener)
    }

    fun refresh() { // current position and length from the player
        positionSeconds = player.currentPosition / 1000f
        durationSeconds = player.duration.coerceAtLeast(0L) / 1000f
    }

    fun togglePlayPause() {
        if (isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.play()
        }
    }

    fun seekTo(seconds: Float) {
        player.seekTo((seconds * 1000).toLong())
        positionSeconds = seconds
    }

    fun skipBy(deltaSeconds: Float) { // for the -10 s and +10 s buttons
        val target = positionSeconds + deltaSeconds
        val end = if (durationSeconds > 0f) durationSeconds else target
        seekTo(target.coerceIn(0f, end))
    }

    fun playFrom(seconds: Float) {
        seekTo(seconds)
        player.play()
    }

    fun release() {
        player.removeListener(listener)
        player.release()
    }
}

@Composable
fun rememberAudioPlayer(audioPath: String, enabled: Boolean = true): AudioPlayerState {
    val context = LocalContext.current
    val state = remember(audioPath, enabled) {
        val player = ExoPlayer.Builder(context).build().apply {
            if (!enabled) return@apply // the audio of the note was deleted, nothing to play
            val uri = if (audioPath.isBlank()) {
                //play temporary test file
                Uri.parse("android.resource://${context.packageName}/${R.raw.test_note}")
            } else {
                Uri.fromFile(File(audioPath))
            }
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
        }
        AudioPlayerState(player)
    }

    DisposableEffect(state) {
        onDispose { state.release() }
    }

    LaunchedEffect(state) {
        while (true) {
            state.refresh()
            delay(250)
        }
    }

    return state
}