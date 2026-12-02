package org.arcmediaserver.android

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import org.arcmediaserver.android.ui.components.BackdropCover
import org.arcmediaserver.android.ui.components.LocalBackdropCover
import org.arcmediaserver.android.ui.theme.ArcColors
import org.arcmediaserver.android.ui.theme.drawWash
import org.arcmediaserver.android.data.ArcLog
import org.arcmediaserver.android.ui.ArcNavHost
import org.arcmediaserver.android.watchnext.DeepLink
import org.arcmediaserver.android.ui.theme.ArcTheme
import org.arcmediaserver.android.ui.theme.ArcMobileTheme
import org.arcmediaserver.android.ui.mobile.MobileNavHost
import org.arcmediaserver.android.ui.mobile.MobileFriendHandoff
import org.arcmediaserver.android.data.FriendAppHandoff

class MainActivity : ComponentActivity() {
    private companion object {
        val processNavigationKey = java.util.UUID.randomUUID().toString()
    }

    private val friendHandoff = mutableStateOf<FriendAppHandoff?>(null)
    private val mobileNavigationKey = mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) resumeFrom(intent)
        if (savedInstanceState != null) receiveFriendHandoff(intent)
        val tv = FormFactor.isTv(this)
        // Phones and tablets draw under the status and navigation bars, as Android 15 and later
        // expect of every app; the TV keeps its full-screen window.
        if (!tv) enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        ArcLog.Android.info(if (tv) "starting the TV interface" else "starting the phone and tablet interface")
        setContent {
            // Android can restore a task's navigation after process death. That is a fresh
            // launch, while recreation in this process and returning from Home keep their state.
            key(processNavigationKey) {
                if (!tv) {
                    ArcMobileTheme {
                        LaunchedEffect(Unit) {
                            withFrameNanos { }
                            window.setBackgroundDrawable(null)
                        }
                        Box(Modifier.fillMaxSize()) {
                            org.arcmediaserver.android.ui.theme.PageWash()
                            key(mobileNavigationKey.value) { MobileNavHost() }
                            friendHandoff.value?.let { handoff ->
                                key(handoff) {
                                    MobileFriendHandoff(
                                        handoff = handoff,
                                        container = (application as ArcApplication).container,
                                        onClose = { clearFriendHandoff() },
                                        onAccepted = { clearFriendHandoff(); mobileNavigationKey.value++ },
                                        onBrowser = {
                                            startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(handoff.browserUrl.toString())))
                                            clearFriendHandoff()
                                        },
                                    )
                                }
                            }
                        }
                    }
                } else ArcTheme {
                    // The page colour is painted here, once, and not where an opaque backdrop
                    // fills the screen; the window's own background (the same colour, shown while
                    // Arc starts) goes after the first frame, so it isn't painted under this too.
                    val cover = remember { BackdropCover() }
                    LaunchedEffect(Unit) {
                        withFrameNanos { }
                        window.setBackgroundDrawable(null)
                    }
                    CompositionLocalProvider(LocalBackdropCover provides cover) {
                        Box(Modifier.fillMaxSize().drawBehind {
                            if (cover.count == 0) ArcColors.Wash.let { (tl, tr, bl, br) -> drawWash(tl, tr, bl, br) }
                        }) {
                            ArcNavHost()
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        resumeFrom(intent)
    }

    /** On screen: Arc's live updates keep what's shown current. */
    override fun onStart() {
        super.onStart()
        (application as ArcApplication).container.live.start()
    }

    /** Leaving the app: Google TV's Continue watching row shows where things were left; no live updates. */
    override fun onStop() {
        super.onStop()
        val container = (application as ArcApplication).container
        container.live.stop()
        container.syncWatchNext()
        container.deviceLogs.flush()
    }

    /** A title chosen in Google TV's Continue watching row: it plays once the app is ready. */
    private fun resumeFrom(intent: Intent?) {
        if (receiveFriendHandoff(intent)) return
        val id = DeepLink.itemToPlay(intent?.data) ?: return
        ArcLog.Android.info("resuming a title from the TV's home screen")
        (application as ArcApplication).container.pendingPlay.value = id
    }

    private fun receiveFriendHandoff(intent: Intent?): Boolean {
        if (intent?.action != Intent.ACTION_VIEW || FormFactor.isTv(this)) return false
        val handoff = FriendAppHandoff.parse(intent.dataString) ?: return false
        friendHandoff.value = handoff
        return true
    }

    private fun clearFriendHandoff() {
        friendHandoff.value = null
        // A consumed or dismissed invitation should not reappear on activity recreation.
        setIntent(Intent(Intent.ACTION_MAIN))
    }
}
