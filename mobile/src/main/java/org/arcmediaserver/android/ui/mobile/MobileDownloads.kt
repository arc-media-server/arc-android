package org.arcmediaserver.android.ui.mobile

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.arcmediaserver.android.ArcApplication
import org.arcmediaserver.android.R
import org.arcmediaserver.android.data.Item
import org.arcmediaserver.android.downloads.DownloadState
import org.arcmediaserver.android.downloads.Downloads
import org.arcmediaserver.android.downloads.LocalDownload
import org.arcmediaserver.android.ui.components.ArcIcons
import org.arcmediaserver.android.ui.components.Artwork
import org.arcmediaserver.android.ui.components.ProgressLine
import org.arcmediaserver.android.ui.components.WatchBadge
import org.arcmediaserver.android.ui.components.episodeWithTitle
import org.arcmediaserver.android.ui.theme.ArcColors

/** What the Downloads screen and a title's page can do with a download. */
class DownloadActions(
    val play: (LocalDownload) -> Unit,
    val pause: (LocalDownload) -> Unit,
    val resume: (LocalDownload) -> Unit,
    val retry: (LocalDownload) -> Unit,
    val delete: (LocalDownload) -> Unit,
    /** Downloads, from a title's page (null on the Downloads screen itself). */
    val openDownloads: (() -> Unit)? = null,
)

@Composable
fun rememberDownloadActions(onPlay: (LocalDownload) -> Unit, onOpenDownloads: (() -> Unit)? = null): DownloadActions {
    val downloads = (LocalContext.current.applicationContext as ArcApplication).container.downloads
    return remember(downloads, onPlay, onOpenDownloads) {
        DownloadActions(
            play = onPlay,
            pause = { downloads.pause(it.key) },
            resume = { downloads.resume(it.key) },
            retry = { downloads.retry(it.key) },
            delete = { downloads.delete(it.key) },
            openDownloads = onOpenDownloads,
        )
    }
}

/** The signed-in profile's downloads, kept up to date. */
@Composable
fun rememberMyDownloads(): List<LocalDownload> {
    val downloads = (LocalContext.current.applicationContext as ArcApplication).container.downloads
    val all by downloads.all.collectAsStateWithLifecycle()
    return remember(all) { downloads.mine(all) }
}

/** A download's picture: its own copy once it's here, else Arc's. */
fun LocalDownload.item(downloads: Downloads): Item = asItem { role ->
    assets.firstOrNull { it.role == role && it.done }?.let { downloads.fileOf(this, it).toURI().toString() }
        ?: poster.takeIf { role == LocalDownload.POSTER }
}

@Composable
fun MobileDownloadsRoute(onBack: (() -> Unit)?, onPlay: (LocalDownload) -> Unit) {
    val container = (LocalContext.current.applicationContext as ArcApplication).container
    val mine = rememberMyDownloads()
    val free = remember(mine.size, mine.count { it.state == DownloadState.Available }) { container.downloads.store.root.let { it.mkdirs(); it.usableSpace } }
    MobileDownloadsScreen(
        mine.map { it to it.item(container.downloads) },
        free = free,
        actions = rememberDownloadActions(onPlay),
        onBack = onBack,
    )
}

/**
 * The profile's downloads on this device, newest first, as Plex's: each with its picture, what it
 * is, and where it's up to (with a bar while it comes). A finished one plays at a tap, even with no
 * connection; ⋯ pauses, resumes, tries again or deletes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileDownloadsScreen(list: List<Pair<LocalDownload, Item>>, free: Long, actions: DownloadActions, onBack: (() -> Unit)?) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf<LocalDownload?>(null) }
    Scaffold(
        containerColor = ArcColors.Background,
        // Inside the tabs, their frame already keeps clear of the system bars.
        contentWindowInsets = if (onBack == null) androidx.compose.foundation.layout.WindowInsets(0) else androidx.compose.material3.ScaffoldDefaults.contentWindowInsets,
        // As a page (from "can't connect", or Go to Downloads) it has its own bar; as the
        // Downloads tab it sits under the tabs' bar.
        topBar = {
            if (onBack != null) TopAppBar(
                title = { Text(stringResource(R.string.downloads_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(ArcIcons.ArrowLeft, contentDescription = stringResource(R.string.mobile_back)) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ArcColors.Background),
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "free") {
                Text(
                    stringResource(R.string.downloads_free, Formatter.formatShortFileSize(context, free)),
                    style = MaterialTheme.typography.bodySmall, color = ArcColors.Muted,
                    modifier = Modifier.padding(horizontal = pageMargin(), vertical = 4.dp),
                )
            }
            if (list.isEmpty()) item(key = "empty") {
                Text(
                    stringResource(R.string.downloads_empty),
                    style = MaterialTheme.typography.bodyLarge, color = ArcColors.Muted,
                    modifier = Modifier.padding(horizontal = pageMargin(), vertical = 24.dp),
                )
            }
            items(list, key = { it.first.key }) { (d, item) ->
                DownloadRow(d, item, onClick = { if (d.state == DownloadState.Available) actions.play(d) else menu = d }, onMore = { menu = d })
            }
        }
    }
    menu?.let { d -> DownloadSheet(list.firstOrNull { it.first.key == d.key }?.first ?: d, actions, onDismiss = { menu = null }) }
}

@Composable
private fun DownloadRow(d: LocalDownload, item: Item, onClick: () -> Unit, onMore: () -> Unit) {
    val margin = pageMargin()
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = margin, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(64.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp))) {
            Artwork(item.images?.primary, label = "", modifier = Modifier.fillMaxSize())
            if (d.state == DownloadState.Available) {
                WatchBadge(item)
                ProgressLine(item.resumeMs.takeIf { it > 0 && d.durationMs > 0 }?.let { (it.toFloat() / d.durationMs).coerceIn(0f, 1f) })
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(if (d.isEpisode) d.seriesTitle ?: d.title else d.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val detail = if (d.isEpisode) episodeWithTitle(item) else listOfNotNull(d.year?.toString(), sizeText(d)).joinToString(" · ")
            if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = ArcColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (d.state != DownloadState.Available) {
                Text(
                    downloadStatus(d), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = if (d.state == DownloadState.Failed) ArcColors.Error else ArcColors.Muted,
                    modifier = Modifier.padding(top = 2.dp),
                )
                if (d.active && !d.paused) {
                    val fraction = downloadFraction(d)
                    val bar = Modifier.fillMaxWidth().padding(top = 6.dp, end = 8.dp).height(4.dp).clip(RoundedCornerShape(2.dp))
                    if (fraction != null) LinearProgressIndicator(progress = { fraction }, modifier = bar, color = ArcColors.Foreground, trackColor = ArcColors.Surface3, drawStopIndicator = {})
                    else LinearProgressIndicator(modifier = bar, color = ArcColors.Foreground, trackColor = ArcColors.Surface3)
                }
            } else if (d.isEpisode) {
                sizeText(d)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = ArcColors.Muted) }
            }
        }
        IconButton(onClick = onMore) { Icon(ArcIcons.More, contentDescription = stringResource(R.string.action_more)) }
    }
}

/** The actions for one download: Play, Pause or Resume, Try Again, Delete Download, Downloads. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadSheet(d: LocalDownload, actions: DownloadActions, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = ArcColors.Surface) {
        DownloadSheetBody(d, actions, onDismiss)
    }
}

@Composable
fun DownloadSheetBody(d: LocalDownload, actions: DownloadActions, onDismiss: () -> Unit) {
    Column(Modifier.padding(bottom = 24.dp)) {
        Text(if (d.isEpisode) listOfNotNull(d.seriesTitle, d.title).joinToString(" · ") else d.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 24.dp))
        Text(
            if (d.state == DownloadState.Available) listOfNotNull(stringResource(R.string.download_done), sizeText(d)).joinToString(" · ") else downloadStatus(d),
            style = MaterialTheme.typography.bodyMedium, color = if (d.state == DownloadState.Failed) ArcColors.Error else ArcColors.Muted,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 2.dp, bottom = 8.dp),
        )
        fun act(f: (LocalDownload) -> Unit) = { onDismiss(); f(d) }
        if (d.state == DownloadState.Available) SheetRow(ArcIcons.Play, stringResource(R.string.action_play), act(actions.play))
        if (d.active && !d.paused) SheetRow(ArcIcons.Pause, stringResource(R.string.download_pause), act(actions.pause))
        if (d.active && d.paused) SheetRow(ArcIcons.Download, stringResource(R.string.download_resume), act(actions.resume))
        if (d.state == DownloadState.Failed) SheetRow(ArcIcons.RotateCw, stringResource(R.string.download_retry), act(actions.retry))
        SheetRow(ArcIcons.Trash, stringResource(R.string.download_delete), act(actions.delete))
        actions.openDownloads?.let { open -> SheetRow(ArcIcons.Download, stringResource(R.string.downloads_go), { onDismiss(); open() }) }
    }
}

@Composable
private fun SheetRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = { Icon(icon, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = ArcColors.Surface),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/**
 * A title page's Download button: Download, then where it's up to (a ring filling as it comes),
 * then Downloaded. Tapped once it's started, it offers the download's actions.
 */
@Composable
fun DownloadIndicator(d: LocalDownload?, size: Dp = 24.dp) {
    when {
        d == null -> Icon(ArcIcons.Download, contentDescription = null, modifier = Modifier.size(size))
        d.state == DownloadState.Available -> Icon(ArcIcons.CircleCheck, contentDescription = null, modifier = Modifier.size(size))
        d.state == DownloadState.Failed -> Icon(ArcIcons.CircleAlert, contentDescription = null, tint = ArcColors.Error, modifier = Modifier.size(size))
        d.paused -> Icon(ArcIcons.Pause, contentDescription = null, modifier = Modifier.size(size))
        else -> Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            val fraction = downloadFraction(d)
            if (fraction != null) CircularProgressIndicator(progress = { fraction }, modifier = Modifier.size(size - 2.dp), strokeWidth = 2.5.dp, color = ArcColors.Foreground, trackColor = ArcColors.Surface3, gapSize = 0.dp)
            else CircularProgressIndicator(modifier = Modifier.size(size - 2.dp), strokeWidth = 2.5.dp, color = ArcColors.Foreground, trackColor = ArcColors.Surface3)
        }
    }
}

/** The Download button's label. */
@Composable
fun downloadLabel(d: LocalDownload?): String = when {
    d == null -> stringResource(R.string.download_action)
    d.state == DownloadState.Available -> stringResource(R.string.download_done)
    d.state == DownloadState.Failed -> stringResource(R.string.download_failed)
    d.paused -> stringResource(R.string.download_paused)
    else -> downloadFraction(d)?.let { stringResource(R.string.download_percent, (it * 100).toInt()) } ?: stringResource(R.string.download_queued)
}

/** How far it has got, when that's known: Arc's preparing percentage, then the bytes here. */
fun downloadFraction(d: LocalDownload): Float? = when (d.state) {
    DownloadState.Preparing -> d.preparePercent?.let { it / 100f }
    DownloadState.Downloading, DownloadState.Verifying -> if (d.bytesTotal > 0) (d.bytesDone.toFloat() / d.bytesTotal).coerceIn(0f, 1f) else null
    else -> null
}

/** Where a download is up to, in words. */
@Composable
fun downloadStatus(d: LocalDownload): String {
    val context = LocalContext.current
    return when {
        d.state == DownloadState.Failed -> stringResource(problemText(d.problem))
        d.paused -> stringResource(R.string.download_paused)
        d.waiting -> stringResource(R.string.download_waiting)
        d.state == DownloadState.Queued -> stringResource(R.string.download_queued)
        d.state == DownloadState.Preparing -> d.preparePercent?.let { stringResource(R.string.download_preparing_percent, it) } ?: stringResource(R.string.download_preparing)
        d.state == DownloadState.Verifying -> stringResource(R.string.download_verifying)
        d.state == DownloadState.Downloading -> stringResource(R.string.download_progress, Formatter.formatShortFileSize(context, d.bytesDone), Formatter.formatShortFileSize(context, d.bytesTotal))
        else -> stringResource(R.string.download_done)
    }
}

/** A failure's words, from Arc's reason code or this device's own. */
fun problemText(code: String?): Int = when (code) {
    "no_space" -> R.string.download_problem_no_space
    "not_downloadable" -> R.string.download_problem_not_downloadable
    "not_allowed" -> R.string.download_problem_not_allowed
    "digest_mismatch" -> R.string.download_problem_damaged
    "gone" -> R.string.download_problem_gone
    "conversion_storage_limit" -> R.string.download_problem_server_full
    else -> R.string.download_problem_failed
}

@Composable
private fun sizeText(d: LocalDownload): String? =
    d.bytesTotal.takeIf { it > 0 && d.state == DownloadState.Available }?.let { Formatter.formatShortFileSize(LocalContext.current, it) }

/**
 * Asks once to show notifications (Android 13 and later), so a download's progress shows while
 * the app is in the background. Downloads work either way.
 */
@Composable
fun rememberAskNotifications(): () -> Unit {
    val context = LocalContext.current
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
    return remember(context) {
        {
            if (android.os.Build.VERSION.SDK_INT >= 33 &&
                androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) runCatching { launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
}
