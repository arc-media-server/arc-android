package org.arcmediaserver.android.ui.link

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.arcmediaserver.android.R
import org.arcmediaserver.android.ui.arcViewModel
import org.arcmediaserver.android.ui.components.Spinner
import org.arcmediaserver.android.ui.components.requestWhenReady
import org.arcmediaserver.android.ui.launch.Destination
import org.arcmediaserver.android.ui.server.BackdropGlow
import org.arcmediaserver.android.ui.theme.ArcColors

@Composable
internal fun SharedTvLinkRoute(onLinked: (Destination) -> Unit, onBack: () -> Unit) {
    val vm = arcViewModel { SharedTvLinkViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(vm) {
        vm.start()
        onStopOrDispose { vm.cancel() }
    }
    LaunchedEffect(state) {
        (state as? SharedLinkUi.Complete)?.let { onLinked(it.destination) }
    }
    val connecting = (state as? SharedLinkUi.Confirm)?.connecting == true
    BackHandler { if (!connecting) onBack() }
    SharedTvLinkScreen(state, vm::start, vm::connect, onBack)
}

@Composable
internal fun SharedTvLinkScreen(
    state: SharedLinkUi,
    onNewCode: () -> Unit,
    onConnect: () -> Unit,
    onBack: () -> Unit,
) {
    val primary = remember { FocusRequester() }
    val preparing = state is SharedLinkUi.Starting || state is SharedLinkUi.Waiting
    val connecting = (state as? SharedLinkUi.Confirm)?.connecting == true
    Box(Modifier.fillMaxSize().background(ArcColors.Background), contentAlignment = Alignment.Center) {
        BackdropGlow()
        Column(
            Modifier.widthIn(max = 720.dp).padding(horizontal = 48.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.shared_tv_title), style = MaterialTheme.typography.displaySmall)
            when (state) {
                SharedLinkUi.Starting, is SharedLinkUi.Complete -> Spinner()
                is SharedLinkUi.Waiting -> {
                    Text(stringResource(R.string.shared_tv_instructions), color = ArcColors.Muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                        LinkQr(state.code, state.verification)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LinkCode(stringResource(R.string.shared_tv_link_code), state.code)
                            LinkCode(stringResource(R.string.shared_tv_verification), state.verification)
                        }
                    }
                    Text(stringResource(R.string.shared_tv_waiting), color = ArcColors.Muted)
                }
                is SharedLinkUi.Confirm -> {
                    Text(stringResource(R.string.shared_tv_confirm), color = ArcColors.Muted)
                    Text(state.origin, style = MaterialTheme.typography.headlineSmall)
                }
                SharedLinkUi.Expired -> Text(stringResource(R.string.shared_tv_expired), color = ArcColors.Muted)
                SharedLinkUi.Failed -> Text(stringResource(R.string.shared_tv_failed), color = ArcColors.Muted)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!preparing && state !is SharedLinkUi.Complete) {
                    Button(
                        onClick = if (state is SharedLinkUi.Confirm) onConnect else onNewCode,
                        enabled = !connecting,
                        modifier = Modifier.focusRequester(primary),
                    ) {
                        val label = when {
                            connecting -> R.string.server_checking
                            state is SharedLinkUi.Confirm -> R.string.shared_tv_connect
                            else -> R.string.shared_tv_new_code
                        }
                        Text(stringResource(label))
                    }
                }
                OutlinedButton(
                    onClick = onBack,
                    enabled = !connecting,
                    modifier = if (preparing) Modifier.focusRequester(primary) else Modifier,
                ) { Text(stringResource(R.string.shared_tv_back)) }
            }
        }
    }
    // Waiting after initial startup keeps focus on Back. Offer, expiry and failure have a new action.
    LaunchedEffect(preparing, state is SharedLinkUi.Confirm) {
        if (state !is SharedLinkUi.Complete) primary.requestWhenReady()
    }
}

@Composable
private fun LinkCode(label: String, code: String) {
    Column {
        Text(label, color = ArcColors.Muted)
        Text(code.chunked(4).joinToString("–"), style = MaterialTheme.typography.headlineLarge, fontFamily = FontFamily.Monospace)
    }
}

/** The QR carries the same two values printed beside it and never carries a credential. */
@Composable
private fun LinkQr(code: String, verification: String) {
    val bitmap = remember(code, verification) {
        val matrix = QRCodeWriter().encode("ARC-LINK:1:$code:$verification", BarcodeFormat.QR_CODE, 0, 0)
        val pixels = IntArray(matrix.width * matrix.height) { i ->
            if (matrix[i % matrix.width, i / matrix.width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        }
        Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Image(
        bitmap = bitmap,
        contentDescription = stringResource(R.string.shared_tv_qr),
        modifier = Modifier.size(174.dp),
        filterQuality = FilterQuality.None,
    )
}
