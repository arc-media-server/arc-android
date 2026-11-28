package org.arcmediaserver.android.ui.mobile

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer
import org.arcmediaserver.android.R
import org.arcmediaserver.android.data.ArcLog
import org.arcmediaserver.android.ui.player.findActivity

private const val TOGGLE = "org.arcmediaserver.android.PIP_TOGGLE"

/**
 * Picture-in-picture, as Android's video apps and Plex's phone app: leaving the app (Home, or a
 * swipe up) while a video plays carries on in a small window with a Play/Pause button; Back or
 * Close still stop. Android 12 and later go in as the app leaves (a smooth hand-off), older
 * versions when the app is told the person is leaving. A video that's paused just pauses, as
 * before. Returns whether the window is in picture-in-picture now (the player hides its controls).
 */
@Composable
internal fun PictureInPicture(playing: Boolean, width: Int, height: Int, onToggle: () -> Unit): Boolean {
    val activity = LocalContext.current.findActivity() as? ComponentActivity ?: return false
    val supported = remember(activity) { activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) }
    var inPip by remember { mutableStateOf(activity.isInPictureInPictureMode) }
    if (!supported) return false
    val toggle by rememberUpdatedState(onToggle)

    DisposableEffect(activity) {
        val modes = Consumer<PictureInPictureModeChangedInfo> { inPip = it.isInPictureInPictureMode }
        activity.addOnPictureInPictureModeChangedListener(modes)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = toggle()
        }
        ContextCompat.registerReceiver(activity, receiver, IntentFilter(TOGGLE), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            activity.removeOnPictureInPictureModeChangedListener(modes)
            activity.unregisterReceiver(receiver)
            // Off again for the rest of the app: only the player goes into a small window.
            if (Build.VERSION.SDK_INT >= 31) runCatching { activity.setPictureInPictureParams(PictureInPictureParams.Builder().setAutoEnterEnabled(false).build()) }
        }
    }

    val params = remember(playing, width, height) { pipParams(activity, playing, width, height) }
    DisposableEffect(params) {
        runCatching { activity.setPictureInPictureParams(params) }
        val leaving = Runnable {
            if (playing && Build.VERSION.SDK_INT < 31) {
                runCatching { activity.enterPictureInPictureMode(params) }.onFailure { ArcLog.Android.warn("picture-in-picture failed to start: ${it.javaClass.simpleName}") }
            }
        }
        activity.addOnUserLeaveHintListener(leaving)
        onDispose { activity.removeOnUserLeaveHintListener(leaving) }
    }
    return inPip
}

private fun pipParams(activity: ComponentActivity, playing: Boolean, width: Int, height: Int): PictureInPictureParams {
    val intent = PendingIntent.getBroadcast(activity, 0, Intent(TOGGLE).setPackage(activity.packageName), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val label = activity.getString(if (playing) R.string.player_pause else R.string.player_play)
    val action = RemoteAction(
        Icon.createWithResource(activity, if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play),
        label, label, intent,
    )
    return PictureInPictureParams.Builder()
        .setAspectRatio(pipRatio(width, height))
        .setActions(listOf(action))
        .apply {
            if (Build.VERSION.SDK_INT >= 31) {
                setAutoEnterEnabled(playing)
                setSeamlessResizeEnabled(true)
            }
        }
        .build()
}

/** The video's shape, within what Android allows a small window (2.39:1 at most either way); 16:9 until it's known. */
internal fun pipRatio(width: Int, height: Int): Rational {
    if (width <= 0 || height <= 0) return Rational(16, 9)
    val r = width.toDouble() / height
    return when {
        r > 2.39 -> Rational(239, 100)
        r < 1 / 2.39 -> Rational(100, 239)
        else -> Rational(width, height)
    }
}
