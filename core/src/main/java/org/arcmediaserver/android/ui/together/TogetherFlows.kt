package org.arcmediaserver.android.ui.together

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.arcmediaserver.android.AppContainer
import org.arcmediaserver.android.R
import org.arcmediaserver.android.data.Item
import org.arcmediaserver.android.data.ListedRoom
import org.arcmediaserver.android.data.RoomSync
import org.arcmediaserver.android.data.WatchCode
import org.arcmediaserver.android.data.WatchPerson
import org.arcmediaserver.android.data.WatchRoom
import org.arcmediaserver.android.ui.PlayerDest

/*
 * Watch Together's flows that the TV and the phone both draw: choosing people to invite, joining
 * with a code, the note when someone else changes the room, and following the room into the
 * player. Each interface only draws them.
 */

/** Who the picker invites for: a new room for a title, or more people to the room this device hosts. */
sealed interface InviteTarget {
    data class NewRoom(val item: Item, val startMs: Long) : InviteTarget
    data class MoreTo(val itemId: String?) : InviteTarget
}

/**
 * The web's invite dialog (components/WatchTogether.tsx InviteDialog) as state: the people this
 * profile may invite, who's ticked, and Done. For a new room, Done makes it (waiting on everyone's
 * Home row) and sets [made], for Join Now; inside a room it invites more people and calls onDone.
 */
@Stable
class InviteFlow internal constructor(
    private val container: AppContainer,
    private val target: InviteTarget,
    private val scope: CoroutineScope,
    private val onDone: () -> Unit,
) {
    var people by mutableStateOf<List<WatchPerson>?>(null)
        internal set
    var failed by mutableStateOf(false)
        internal set
    var chosen by mutableStateOf(setOf<String>())
        private set
    var busy by mutableStateOf(false)
        private set
    /** A string resource saying why Done didn't work. */
    var problem by mutableStateOf<Int?>(null)
        private set
    /** The room Done made (a new room only). */
    var made by mutableStateOf<ListedRoom?>(null)
        private set
    internal var loads by mutableIntStateOf(0)

    val title: String? get() = (target as? InviteTarget.NewRoom)?.item?.title
    val itemId: String? get() = when (target) {
        is InviteTarget.NewRoom -> target.item.id
        is InviteTarget.MoreTo -> target.itemId
    }

    /** Ticks or unticks [p]; someone who can't watch the title can't be chosen. */
    fun toggle(p: WatchPerson) {
        if (!p.canWatch) return
        chosen = if (p.id in chosen) chosen - p.id else chosen + p.id
    }

    fun retry() { loads++ }

    fun done() {
        if (busy || chosen.isEmpty()) return
        busy = true
        problem = null
        scope.launch {
            when (target) {
                is InviteTarget.NewRoom -> {
                    val (result, room) = container.together.invite(target.item, target.startMs, chosen.toList())
                    if (room != null) made = room else problem = problemFor(result)
                }
                is InviteTarget.MoreTo -> {
                    val result = container.together.inviteMore(chosen.toList())
                    if (result == InviteResult.Done) onDone() else problem = problemFor(result)
                }
            }
            busy = false
        }
    }
}

@Composable
fun rememberInviteFlow(container: AppContainer, target: InviteTarget, onDone: () -> Unit): InviteFlow {
    val scope = rememberCoroutineScope()
    val flow = remember(target) { InviteFlow(container, target, scope, onDone) }
    LaunchedEffect(flow, flow.loads) {
        flow.failed = false
        val list = container.together.people(flow.itemId)
        if (list == null) flow.failed = true else flow.people = list
    }
    return flow
}

/** Why Done didn't work, as a string resource (null when it did). */
fun problemFor(result: InviteResult): Int? = when (result) {
    InviteResult.Done -> null
    InviteResult.TooManyRooms -> R.string.together_too_many_rooms
    InviteResult.Failed -> R.string.together_invite_failed
}

/** What an invitee's line says: can't watch this title, a friend, or the household. */
fun personDetail(p: WatchPerson): Int = when {
    !p.canWatch -> R.string.together_cant_watch
    p.friend -> R.string.together_friend
    else -> R.string.together_household
}

/**
 * Join with a code the host shared: typed as the host reads it (letters and digits, the dash added
 * after four), and the web's messages when it doesn't work. Joining opens the room's lobby.
 */
@Stable
class JoinFlow internal constructor(private val container: AppContainer, private val scope: CoroutineScope, private val onJoined: () -> Unit) {
    var code by mutableStateOf("")
        private set
    var problem by mutableStateOf<JoinProblem?>(null)
        private set
    var joining by mutableStateOf(false)
        private set
    val ready: Boolean get() = WatchCode.normalize(code).length == 8

    fun type(typed: String) {
        code = WatchCode.format(WatchCode.normalize(typed).take(8))
        problem = null
    }

    /** Joins; [before] runs first (hiding the keyboard). */
    fun join(before: () -> Unit = {}) {
        if (!ready || joining) return
        joining = true
        problem = null
        before()
        scope.launch {
            problem = container.together.join(WatchCode.normalize(code))
            joining = false
            if (problem == null) {
                code = ""
                onJoined()
            }
        }
    }
}

@Composable
fun rememberJoinFlow(container: AppContainer, onJoined: () -> Unit): JoinFlow {
    val scope = rememberCoroutineScope()
    return remember { JoinFlow(container, scope, onJoined) }
}

/** The web's words for a code that didn't work. */
fun joinProblemText(p: JoinProblem): Int = when (p) {
    JoinProblem.CodeNotFound -> R.string.together_code_not_found
    JoinProblem.TooManyTries -> R.string.together_too_many_tries
    JoinProblem.Failed -> R.string.together_join_failed
}

/** "Paused by Jo", "Played by Jo" or "Moved by Jo" for three seconds after someone else changes the room. */
@Composable
fun rememberRoomNotice(room: WatchRoom?): String? {
    var before by remember { mutableStateOf<WatchRoom?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val pausedBy = stringResource(R.string.together_paused_by, "%s")
    val playedBy = stringResource(R.string.together_played_by, "%s")
    val movedBy = stringResource(R.string.together_moved_by, "%s")
    LaunchedEffect(room) {
        val after = room ?: run { before = null; return@LaunchedEffect }
        val change = RoomSync.changeBy(before, after)
        before = after
        if (change != null) {
            notice = when (change.first) {
                RoomSync.Change.Paused -> pausedBy
                RoomSync.Change.Played -> playedBy
                RoomSync.Change.Moved -> movedBy
            }.replace("%s", change.second)
            delay(3_000)
            notice = null
        }
    }
    return notice
}

/** "Waiting for Sam… 7s": who the room waits for, with the seconds left (at most ten). */
@Composable
fun waitingText(room: WatchRoom, serverNow: () -> Long): String {
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(room.revision) { while (true) { delay(500); tick++ } }
    val slow = RoomSync.waitingFor(room)
    val seconds = room.waitUntilMs?.let { maxOf(0L, (it - serverNow() + 999) / 1000) }?.takeIf { tick >= 0 } ?: 0
    val text = if (slow.isNotEmpty()) stringResource(R.string.together_waiting_for, slow.joinToString(", ")) else stringResource(R.string.together_waiting)
    return if (seconds > 0) stringResource(R.string.together_waiting_seconds, text, seconds.toInt()) else text
}

/** The lobby shows until the room first plays (or it was under way on joining). */
@Composable
fun rememberInLobby(room: WatchRoom?): Boolean {
    var done by remember(room?.id) { mutableStateOf(false) }
    if (room != null && RoomSync.startedOnce(room)) done = true
    return room?.available == true && !done
}

/**
 * Watch Together: joining or starting a room opens the player on the room's title, where the room
 * is; a new title in the room (the host's Up Next) replaces the player that showed the last one.
 * A title this profile may not play opens nothing (the room says so to the others).
 */
@Composable
fun FollowWatchTogether(nav: NavHostController, container: AppContainer) {
    LaunchedEffect(Unit) {
        container.together.session.collectLatest { session ->
            if (session == null) return@collectLatest
            session.room.map { if (it.available) it.itemId else null }.distinctUntilChanged().collect { itemId ->
                if (itemId == null) return@collect
                val start = session.expected()
                nav.navigate(PlayerDest(itemId, start, together = true)) {
                    val current = nav.currentBackStackEntry?.destination
                    if (current?.hasRoute<PlayerDest>() == true) popUpTo(current.id) { inclusive = true }
                }
            }
        }
    }
}

/** A room's lines on its menu: who hosts, who's watching and who's invited, as the web's. */
@Composable
fun roomLines(room: ListedRoom): List<String> = listOfNotNull(
    if (room.hosting) stringResource(R.string.together_youre_hosting) else stringResource(R.string.together_hosted_by, room.hostName),
    room.participants.takeIf { it.isNotEmpty() }?.let { androidx.compose.ui.res.pluralStringResource(R.plurals.together_watching_names, it.size, it.joinToString(", ")) },
    room.invited.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.together_invited_names, it.joinToString(", ")) },
)
