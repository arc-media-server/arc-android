package org.arcmediaserver.android.ui.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.arcmediaserver.android.AppContainer
import org.arcmediaserver.android.R
import org.arcmediaserver.android.data.ListedRoom
import org.arcmediaserver.android.data.RoomEnd
import org.arcmediaserver.android.data.WatchCode
import org.arcmediaserver.android.data.WatchPerson
import org.arcmediaserver.android.data.WatchRoom
import org.arcmediaserver.android.ui.components.ArcIcons
import org.arcmediaserver.android.ui.theme.ArcColors
import org.arcmediaserver.android.ui.together.InviteTarget
import org.arcmediaserver.android.ui.together.JoinProblem
import org.arcmediaserver.android.ui.together.RoomCode
import org.arcmediaserver.android.ui.together.joinProblemText
import org.arcmediaserver.android.ui.together.personDetail
import org.arcmediaserver.android.ui.together.rememberInviteFlow
import org.arcmediaserver.android.ui.together.rememberJoinFlow
import org.arcmediaserver.android.ui.together.rememberRoomNotice
import org.arcmediaserver.android.ui.together.roomLines
import org.arcmediaserver.android.ui.together.statusOf
import org.arcmediaserver.android.ui.together.waitingText

/*
 * Watch Together on the phone: the TV's flows (core's ui/together) drawn as Material sheets, and
 * the lobby and notes over the player. Rooms, invitations and codes behave as on the TV and web.
 */

private val rowColors @Composable get() = ListItemDefaults.colors(containerColor = Color.Transparent)

/** A sheet with no title header (the room's and the code's), Material's bottom sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TogetherSheet(onClose: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = ArcColors.Surface2) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp)) { content() }
    }
}

/**
 * Watch Together from a card's or title's menu: who to invite, then Done (a room waiting on their
 * Home rows, with Join Now), or Use a Code Instead (a room now, its lobby in the player). Inside a
 * room ([InviteTarget.MoreTo]) Done invites more people.
 */
@Composable
internal fun InvitePage(container: AppContainer, target: InviteTarget, onUseCode: (() -> Unit)?, onClose: () -> Unit) {
    val flow = rememberInviteFlow(container, target, onDone = onClose)
    val made = flow.made
    if (made != null) {
        RoomMadePage(container, made, onClose)
        return
    }
    InviteList(flow.title, flow.people, flow.failed, flow.chosen, flow.busy, flow.problem, flow::toggle, flow::retry, flow::done, onUseCode)
}

/** The invite list without loading or sending anything (so screenshots can draw it). */
@Composable
internal fun InviteList(
    title: String?,
    people: List<WatchPerson>?,
    failed: Boolean,
    chosen: Set<String>,
    busy: Boolean,
    problem: Int?,
    onToggle: (WatchPerson) -> Unit,
    onRetry: () -> Unit,
    onDone: () -> Unit,
    onUseCode: (() -> Unit)?,
) {
    Text(stringResource(R.string.together_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
    Text(
        if (title != null) stringResource(R.string.together_invite_body, title) else stringResource(R.string.together_invite_more_body),
        style = MaterialTheme.typography.bodyMedium, color = ArcColors.Muted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
    problem?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = ArcColors.Surface3)
    when {
        failed -> TextButton(onClick = onRetry, modifier = Modifier.padding(horizontal = 8.dp)) { Text(stringResource(R.string.together_people_failed)) }
        people == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        people.isEmpty() -> Text(stringResource(R.string.together_nobody_to_invite), style = MaterialTheme.typography.bodyMedium, color = ArcColors.Muted, modifier = Modifier.padding(16.dp))
        else -> Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
            people.forEach { p ->
                ListItem(
                    headlineContent = { Text(p.name, color = if (p.canWatch) ArcColors.Foreground else ArcColors.Muted) },
                    supportingContent = { Text(stringResource(personDetail(p)), color = ArcColors.Muted) },
                    leadingContent = { org.arcmediaserver.android.ui.profiles.Avatar(org.arcmediaserver.android.data.Profile(id = p.id, name = p.name, color = p.color ?: "violet"), 36.dp) },
                    trailingContent = { androidx.compose.material3.Checkbox(checked = p.id in chosen, onCheckedChange = { onToggle(p) }, enabled = p.canWatch) },
                    colors = rowColors,
                    modifier = Modifier.clickable(enabled = p.canWatch) { onToggle(p) },
                )
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onUseCode != null) TextButton(onClick = onUseCode) { Text(stringResource(R.string.together_use_code)) }
        Spacer(Modifier.weight(1f))
        Button(onClick = onDone, enabled = chosen.isNotEmpty() && !busy) {
            Text(stringResource(if (busy) R.string.together_inviting else R.string.together_done))
        }
    }
}

/** "Your room for Dune is ready. It's on Home under Watch Together." with Join Now and Not Now. */
@Composable
internal fun RoomMadePage(container: AppContainer, room: ListedRoom, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }
    RoomMadeBody(room.item.title, failed, onJoin = { scope.launch { if (container.together.accept(room.id)) onClose() else failed = true } }, onClose)
}

@Composable
internal fun RoomMadeBody(title: String, failed: Boolean, onJoin: () -> Unit, onClose: () -> Unit) {
    Text(stringResource(R.string.together_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
    Text(stringResource(R.string.together_room_made, title), style = MaterialTheme.typography.bodyMedium, color = ArcColors.Muted, modifier = Modifier.padding(16.dp))
    if (failed) Text(stringResource(R.string.together_join_failed), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp))
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        TextButton(onClick = onClose) { Text(stringResource(R.string.together_not_now)) }
        Button(onClick = onJoin) { Text(stringResource(R.string.together_join_now)) }
    }
}

/**
 * A Watch Together card on Home: Join, or Return to a room this phone is in, then Decline an
 * invitation or Cancel a room this profile made, with who's there and who's invited.
 */
@Composable
internal fun RoomSheet(container: AppContainer, roomId: String, onClose: () -> Unit) {
    val rooms by container.together.rooms.collectAsState()
    val card = rooms.firstOrNull { it.room.id == roomId }
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }
    if (card == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    TogetherSheet(onClose) {
        RoomBody(
            card.item?.title ?: card.room.item.title, card.room, failed,
            onJoin = { scope.launch { if (container.together.accept(roomId)) onClose() else failed = true } },
            onDismiss = { scope.launch { container.together.dismiss(roomId) }; onClose() },
        )
    }
}

@Composable
internal fun RoomBody(title: String, room: ListedRoom, failed: Boolean, onJoin: () -> Unit, onDismiss: () -> Unit) {
    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 16.dp))
    roomLines(room).forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = ArcColors.Muted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) }
    if (failed) Text(stringResource(R.string.together_join_failed), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
    HorizontalDivider(Modifier.padding(top = 12.dp, bottom = 4.dp), color = ArcColors.Surface3)
    ListItem(
        headlineContent = { Text(stringResource(if (room.joined) R.string.together_return else R.string.together_join_action)) },
        leadingContent = { Icon(ArcIcons.Users, contentDescription = null) },
        colors = rowColors, modifier = Modifier.clickable(onClick = onJoin),
    )
    ListItem(
        headlineContent = { Text(stringResource(if (room.hosting) R.string.together_cancel_room else R.string.together_decline)) },
        leadingContent = { Icon(ArcIcons.Close, contentDescription = null) },
        colors = rowColors, modifier = Modifier.clickable(onClick = onDismiss),
    )
}

/**
 * Join Watch Together with the code the host shared (Home's Watch Together button, as the web's
 * profile menu has it). Joining opens the player on the room's lobby.
 */
@Composable
internal fun JoinSheet(container: AppContainer, onClose: () -> Unit) {
    val flow = rememberJoinFlow(container, onJoined = onClose)
    val keyboard = LocalSoftwareKeyboardController.current
    TogetherSheet(onClose) {
        JoinBody(flow.code, flow.problem, ready = flow.ready && !flow.joining, onType = flow::type, onJoin = { flow.join(before = { keyboard?.hide() }) })
    }
}

@Composable
internal fun JoinBody(code: String, problem: JoinProblem?, ready: Boolean, onType: (String) -> Unit, onJoin: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Text(stringResource(R.string.together_join_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.together_join_body), style = MaterialTheme.typography.bodyMedium, color = ArcColors.Muted, modifier = Modifier.padding(vertical = 4.dp))
        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = code,
                onValueChange = onType,
                singleLine = true,
                placeholder = { Text(stringResource(R.string.together_code_placeholder)) },
                isError = problem != null,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Go, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onGo = { onJoin() }),
                textStyle = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = onJoin, enabled = ready) { Text(stringResource(R.string.together_join_action)) }
        }
        problem?.let { Text(stringResource(joinProblemText(it)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(bottom = 8.dp)) }
    }
}

/**
 * Watch Together over the phone's player, as the TV's: the lobby until the room first plays,
 * "Waiting for Sam… 7s" while someone catches up, who paused, played or moved the room, and a note
 * when the title isn't available to this profile or the room has ended.
 */
@Composable
internal fun MobileTogetherOverlays(
    room: WatchRoom?,
    lobby: Boolean,
    ended: RoomEnd?,
    code: RoomCode?,
    serverNow: () -> Long,
    onStart: () -> Unit,
    onLeave: () -> Unit,
    onNewCode: () -> Unit,
    onInvite: (() -> Unit)?,
    onCancel: () -> Unit,
) {
    val notice = rememberRoomNotice(room)
    Box(Modifier.fillMaxSize()) {
        val top = Modifier.align(Alignment.TopCenter)
        when {
            room != null && lobby -> MobileLobby(room, code?.takeIf { it.roomId == room.id }, onStart, onLeave, onNewCode, onInvite, onCancel)
            room != null && !room.available -> Pill(stringResource(R.string.together_unavailable), top)
            room?.state == "waiting" -> Pill(waitingText(room, serverNow), top)
            notice != null -> Pill(notice, top)
            room == null && ended != null -> EndedPill(ended, top)
        }
    }
}

@Composable
private fun Pill(text: String, modifier: Modifier) {
    Row(
        modifier.safeDrawingPadding().padding(top = 56.dp).background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(50))
            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(ArcIcons.Users, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun EndedPill(ended: RoomEnd, modifier: Modifier) {
    var shown by remember(ended) { mutableStateOf(true) }
    LaunchedEffect(ended) { delay(6_000); shown = false }
    if (shown) Pill(stringResource(if (ended == RoomEnd.Ended) R.string.together_ended_by_host else R.string.together_lost), modifier)
}

/**
 * The lobby over the paused player: the title, who's here (the host marked), the code to share
 * (host), then Start, Invite People…, New Code and Cancel for the host, or "Waiting for Sam to
 * start…" and Leave. Back leaves; the host's Cancel ends the room for everyone.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MobileLobby(room: WatchRoom, code: RoomCode?, onStart: () -> Unit, onLeave: () -> Unit, onNewCode: () -> Unit, onInvite: (() -> Unit)?, onCancel: () -> Unit) {
    BackHandler(onBack = onLeave)
    Box(
        // Taps on the dimmed picture stay here, rather than showing the controls behind.
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).clickable(remember { MutableInteractionSource() }, indication = null) {}.safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        // Sideways (as the player always is on a phone) the people sit beside the code and buttons,
        // so everything fits a short screen; upright (a tablet) they stack.
        val config = androidx.compose.ui.platform.LocalConfiguration.current
        val sideways = config.screenWidthDp > config.screenHeightDp
        val card = Modifier.padding(16.dp).widthIn(max = if (sideways) 760.dp else 460.dp).fillMaxWidth()
            .background(ArcColors.Surface2, RoundedCornerShape(24.dp)).verticalScroll(rememberScrollState()).padding(20.dp)
        if (sideways) {
            Row(card, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { LobbyPeople(room) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { LobbyActions(room, code, onStart, onLeave, onNewCode, onInvite, onCancel, stacked = true) }
            }
        } else {
            Column(card, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LobbyPeople(room)
                LobbyActions(room, code, onStart, onLeave, onNewCode, onInvite, onCancel, stacked = false)
            }
        }
    }
}

/** The lobby's title and who's here (the host marked), with who's invited. */
@Composable
private fun LobbyPeople(room: WatchRoom) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(ArcIcons.Users, contentDescription = null, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(stringResource(R.string.together_title), style = MaterialTheme.typography.titleLarge)
            room.item?.title?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = ArcColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
    Text(
        pluralStringResource(R.plurals.together_in_room, room.participants.size, room.participants.size).uppercase(),
        style = MaterialTheme.typography.labelSmall, color = ArcColors.Muted,
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        room.participants.forEach { p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (p.id == room.selfId) stringResource(R.string.together_you, p.name) else p.name,
                    style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (p.id == room.hostId) {
                    Text(stringResource(R.string.together_host), style = MaterialTheme.typography.labelSmall, color = ArcColors.Muted)
                    Spacer(Modifier.width(10.dp))
                }
                Text(statusOf(p), style = MaterialTheme.typography.labelMedium, color = ArcColors.Muted)
            }
        }
        room.invited.forEach { inv ->
            Row {
                Text(inv.name, style = MaterialTheme.typography.bodyLarge, color = ArcColors.Muted, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.together_status_invited), style = MaterialTheme.typography.labelMedium, color = ArcColors.Muted)
            }
        }
    }
}

/** The code to share (host) and the lobby's buttons; [stacked] two to a row, beside the people. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LobbyActions(room: WatchRoom, code: RoomCode?, onStart: () -> Unit, onLeave: () -> Unit, onNewCode: () -> Unit, onInvite: (() -> Unit)?, onCancel: () -> Unit, stacked: Boolean) {
    if (room.hosting && code != null) {
        Column(Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.06f), RoundedCornerShape(14.dp)).padding(14.dp)) {
            Text(stringResource(R.string.together_code_hint), style = MaterialTheme.typography.bodySmall, color = ArcColors.Muted)
            Spacer(Modifier.height(6.dp))
            Text(WatchCode.format(code.code), style = MaterialTheme.typography.headlineMedium)
        }
    }
    if (room.hosting) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = if (stacked) 2 else Int.MAX_VALUE) {
            Button(onClick = onStart) { Text(stringResource(R.string.together_start)) }
            if (onInvite != null) OutlinedButton(onClick = onInvite) { Text(stringResource(R.string.together_invite_people)) }
            if (code != null) OutlinedButton(onClick = onNewCode) { Text(stringResource(R.string.together_new_code)) }
            // Only the host can start, so Cancel ends the room for everyone (as Home's Cancel).
            TextButton(onClick = onCancel) { Text(stringResource(R.string.together_cancel_room)) }
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.together_waiting_for_host, room.hostDisplayName), style = MaterialTheme.typography.bodyMedium, color = ArcColors.Muted, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = onLeave) { Text(stringResource(R.string.together_leave)) }
        }
    }
}
