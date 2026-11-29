package org.arcmediaserver.android.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.withTimeoutOrNull
import org.arcmediaserver.android.ArcApplication
import org.arcmediaserver.android.data.ArcLog
import org.arcmediaserver.android.data.PrerollClip
import org.arcmediaserver.android.ui.components.Spinner

/**
 * Pre-roll videos before a film, as Plex's cinema trailers and the web player
 * (`GET /items/{id}/preroll`, set in the web's Settings): when [enabled], the clips play one after
 * another, each with Skip, then [content] (the film's player) starts. Back leaves the player. A
 * clip that fails, or a list that doesn't come within a few seconds, is passed over: pre-rolls
 * never stand between someone and their film. Shared by the TV and the phone: each draws only its
 * own [skip] button over the clip (the TV's focused at the bottom right, the phone's to tap).
 */
@Composable
fun PrerollGate(
    itemId: String,
    enabled: Boolean,
    onClose: () -> Unit,
    skip: @Composable BoxScope.(onSkip: () -> Unit) -> Unit,
    content: @Composable () -> Unit,
) {
    val container = (LocalContext.current.applicationContext as ArcApplication).container
    var clips by remember { mutableStateOf<List<PrerollClip>?>(if (enabled) null else emptyList()) }
    // Kept across recreation, so a played clip isn't played again.
    var index by rememberSaveable { mutableStateOf(0) }
    var done by rememberSaveable { mutableStateOf(!enabled) }
    LaunchedEffect(itemId, enabled) {
        if (done) return@LaunchedEffect
        val list = withTimeoutOrNull(PREROLL_WAIT_MS) {
            try {
                container.api()?.preroll(itemId).orEmpty()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                ArcLog.Android.warn("pre-rolls didn't load: ${e.javaClass.simpleName}")
                emptyList()
            }
        }
        if (list == null) ArcLog.Android.warn("pre-rolls didn't load in time; playing the film")
        clips = list.orEmpty()
        if (clips.isNullOrEmpty()) done = true else ArcLog.Android.info("player: ${clips!!.size} pre-roll(s) before the film")
    }
    val list = clips
    when {
        done -> content()
        list == null -> {
            BackHandler(onBack = onClose)
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) { Spinner(size = 56.dp) }
        }
        index >= list.size -> LaunchedEffect(Unit) { done = true }
        else -> PrerollClipPlayer(
            list[index],
            onDone = { if (index + 1 >= list.size) done = true else index++ },
            onSkip = {
                ArcLog.Android.debug("player: pre-roll skipped")
                if (index + 1 >= list.size) done = true else index++
            },
            onClose = onClose,
            skip = skip,
        )
    }
}

/** Whether a player opened at [dest] gets the pre-rolls first: a film from its start, alone. */
fun prerollFor(dest: org.arcmediaserver.android.ui.PlayerDest): Boolean =
    dest.preroll && dest.startMs <= 0 && !dest.together && dest.download == null

/** One pre-roll, full screen, with the interface's Skip over it. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun PrerollClipPlayer(
    clip: PrerollClip,
    onDone: () -> Unit,
    onSkip: () -> Unit,
    onClose: () -> Unit,
    skip: @Composable BoxScope.(onSkip: () -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val container = (context.applicationContext as ArcApplication).container
    // The end, a failure and Skip can each move on: only the first counts.
    val finished = remember(clip) { java.util.concurrent.atomic.AtomicBoolean(false) }
    val finish = { action: () -> Unit -> if (finished.compareAndSet(false, true)) action() }
    val player = remember(clip) {
        arcPlayer(context.applicationContext, container).apply {
            setMediaItem(MediaItem.fromUri(container.api()?.absolute(clip.url) ?: clip.url))
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) finish(onDone)
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                ArcLog.Android.warn("pre-roll failed to play: ${error.errorCodeName}; moving on")
                finish(onDone)
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                    isFocusable = false
                    keepScreenOn = true
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { it.player = player },
            onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize(),
        )
        skip { finish(onSkip) }
    }
}

/** How long the pre-roll list may take before the film plays without it. */
private const val PREROLL_WAIT_MS = 3_000L
