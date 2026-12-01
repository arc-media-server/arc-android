package org.arcmediaserver.android.ui

import org.arcmediaserver.android.ui.player.TvPrerollSkip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import org.arcmediaserver.android.ArcApplication
import org.arcmediaserver.android.ui.browse.BrowseRoute
import org.arcmediaserver.android.ui.components.LocalImageUrl
import org.arcmediaserver.android.ui.details.DetailsRoute
import org.arcmediaserver.android.ui.launch.Destination
import org.arcmediaserver.android.ui.launch.LaunchRoute
import org.arcmediaserver.android.ui.person.PersonRoute
import org.arcmediaserver.android.ui.player.PlayerRoute
import org.arcmediaserver.android.ui.profiles.ProfilesRoute
import kotlinx.serialization.Serializable
import org.arcmediaserver.android.tv.BuildConfig
import org.arcmediaserver.android.ui.link.SharedTvLinkRoute
import org.arcmediaserver.android.ui.server.ServerRoute
import org.arcmediaserver.android.ui.signin.SignInRoute

@Serializable
private data object SharedLinkPilotDest

/** Goes somewhere as a fresh start: nothing to go back to (after signing in, or out). */
private fun NavHostController.startAt(route: Any) = navigate(route) { popUpTo(0) { inclusive = true } }

private fun NavHostController.go(destination: Destination) = startAt(
    when (destination) {
        Destination.Server -> ServerDest
        Destination.SignIn -> SignInDest
        Destination.Profiles -> ProfilesDest
        Destination.Home -> BrowseDest
    },
)

@Composable
fun ArcNavHost() {
    val nav = rememberNavController()
    val container = (LocalContext.current.applicationContext as ArcApplication).container
    ResumeFromHomeScreen(nav, container)
    org.arcmediaserver.android.ui.together.FollowWatchTogether(nav, container)
    ArcScreens(container) {
        NavHost(nav, startDestination = LaunchDest) {
            composable<LaunchDest> { LaunchRoute(onDestination = nav::go, onChangeServer = { nav.startAt(ServerDest) }) }
            composable<ServerDest> {
                ServerRoute(
                    onConnected = { nav.startAt(SignInDest) },
                    onSharedLink = if (BuildConfig.SHARED_LINK_PILOT) { { nav.navigate(SharedLinkPilotDest) } } else null,
                )
            }
            if (BuildConfig.SHARED_LINK_PILOT) {
                composable<SharedLinkPilotDest> {
                    SharedTvLinkRoute(onLinked = nav::go, onBack = { nav.popBackStack() })
                }
            }
            composable<SignInDest> { SignInRoute(onSignedIn = nav::go, onChangeServer = { nav.startAt(ServerDest) }) }
            composable<ProfilesDest> {
                ProfilesRoute(onChosen = { nav.startAt(BrowseDest) }, onSignedOut = { nav.startAt(SignInDest) })
            }
            composable<BrowseDest> {
                org.arcmediaserver.android.ui.settings.CrashLogPrompt(container)
                BrowseRoute(
                    onOpen = { item -> nav.navigate(detailsFor(item)) },
                    onPerson = { person -> nav.navigate(PersonDest(person.id)) },
                    onSwitchProfile = { nav.navigate(ProfilesDest) },
                    onSignedOut = { nav.startAt(SignInDest) },
                    onOpenCollection = { c -> nav.navigate(CollectionDest(c.id)) },
                    onOpenPlaylist = { p -> nav.navigate(PlaylistDest(p.id)) },
                    onPlayQueued = { item, entry -> nav.navigate(PlayerDest(item.id, item.resumeMs, entryId = entry)) },
                    onSwitchServer = { nav.startAt(ServerDest) },
                    onPlay = { item, start -> nav.navigate(PlayerDest(item.id, start)) },
                )
            }
            composable<CollectionDest> { entry ->
                org.arcmediaserver.android.ui.browse.CollectionRoute(
                    entry.toRoute<CollectionDest>().id,
                    onOpen = { item -> nav.navigate(detailsFor(item)) },
                    onPlayQueued = { item, entry -> nav.navigate(PlayerDest(item.id, 0, entryId = entry)) },
                )
            }
            composable<PlaylistDest> { entry ->
                org.arcmediaserver.android.ui.browse.PlaylistRoute(
                    entry.toRoute<PlaylistDest>().id,
                    onOpen = { item -> nav.navigate(detailsFor(item)) },
                    onPlayQueued = { item, e -> nav.navigate(PlayerDest(item.id, 0, entryId = e)) },
                )
            }
            composable<DetailsDest> { entry ->
                val dest = entry.toRoute<DetailsDest>()
                DetailsRoute(
                    itemId = dest.itemId,
                    episodeId = dest.episodeId,
                    onPlay = { item, start -> nav.navigate(PlayerDest(item.id, start)) },
                    onOpen = { id -> nav.navigate(DetailsDest(id)) },
                    onPerson = { id -> nav.navigate(PersonDest(id)) },
                    onExtra = { extra -> nav.navigate(ExtraDest(extra.streamUrl)) },
                    onPlayQueued = { item, entry -> nav.navigate(PlayerDest(item.id, item.resumeMs, entryId = entry)) },
                    onPlayVersion = { item, start, file -> nav.navigate(PlayerDest(item.id, start, fileId = file)) },
                )
            }
            composable<ExtraDest> { entry ->
                org.arcmediaserver.android.ui.player.ExtraPlayerRoute(entry.toRoute<ExtraDest>().url, onClose = { nav.popBackStack() })
            }
            composable<PersonDest> { entry ->
                PersonRoute(entry.toRoute<PersonDest>().personId, onOpen = { item -> nav.navigate(detailsFor(item)) })
            }
            composable<PlayerDest> { entry ->
                val dest = entry.toRoute<PlayerDest>()
                // As the web player: pre-rolls only before a film started from the beginning,
                // never when resuming, in Watch Together or playing on to the next title.
                org.arcmediaserver.android.ui.player.PrerollGate(
                    itemId = dest.itemId,
                    enabled = org.arcmediaserver.android.ui.player.prerollFor(dest),
                    onClose = { nav.popBackStack() },
                    skip = { onSkip -> TvPrerollSkip(onSkip) },
                ) {
                PlayerRoute(
                    dest.itemId,
                    dest.startMs,
                    dest.entryId,
                    dest.carryOn,
                    dest.fileId,
                    together = dest.together,
                    onClose = { nav.popBackStack() },
                    // The next title replaces this one, so Back still returns to where play began.
                    onPlayNextEntry = { next, entry ->
                        nav.navigate(PlayerDest(next.id, next.resumeMs, entryId = entry, carryOn = entry == null, preroll = false)) { popUpTo<PlayerDest> { inclusive = true } }
                    },
                )
                }
            }
        }
    }
}

/**
 * What every screen draws inside: artwork addresses on the current server, Hide Spoilers and the
 * card menus. The app's navigation, and the live screenshot test's screens, sit in it.
 */
@Composable
fun ArcScreens(container: org.arcmediaserver.android.AppContainer, content: @Composable () -> Unit) {
    val hideSpoilers by container.hideSpoilers.collectAsState()
    CompositionLocalProvider(
        LocalImageUrl provides { path -> container.api()?.absolute(path) ?: path },
        org.arcmediaserver.android.ui.components.LocalHideSpoilers provides hideSpoilers,
    ) {
        CardMenuHost(container) { content() }
    }
}

/**
 * A title chosen in Google TV's Continue watching row plays once the app is signed in with a
 * profile (past the launch, sign-in and profile screens), from where Arc has it now; Back then
 * goes to wherever the app was (Home on a fresh start). A title Arc can't find opens nothing.
 */
@Composable
private fun ResumeFromHomeScreen(nav: NavHostController, container: org.arcmediaserver.android.AppContainer) {
    val pending by container.pendingPlay.collectAsState()
    val entry by nav.currentBackStackEntryAsState()
    val signedIn = entry?.destination?.let { d ->
        !(d.hasRoute<LaunchDest>() || d.hasRoute<ServerDest>() || d.hasRoute<SignInDest>() || d.hasRoute<ProfilesDest>())
    } ?: false
    LaunchedEffect(pending, signedIn) {
        val id = pending ?: return@LaunchedEffect
        if (!signedIn) return@LaunchedEffect
        container.pendingPlay.value = null
        val item = try {
            container.api()?.item(id)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            org.arcmediaserver.android.data.ArcLog.Android.warn("resuming from the home screen failed: ${e.javaClass.simpleName}")
            null
        } ?: return@LaunchedEffect
        if (!item.playable) { nav.navigate(detailsFor(item)); return@LaunchedEffect }
        nav.navigate(PlayerDest(item.id, item.resumeMs)) { popUpTo<PlayerDest> { inclusive = true } }
    }
}
