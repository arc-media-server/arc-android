package org.arcmediaserver.android.ui.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.arcmediaserver.android.AppContainer
import org.arcmediaserver.android.R
import org.arcmediaserver.android.data.ApiException
import org.arcmediaserver.android.data.FriendAppHandoff
import org.arcmediaserver.android.data.display

@Composable
fun MobileFriendHandoff(
    handoff: FriendAppHandoff,
    container: AppContainer,
    onClose: () -> Unit,
    onAccepted: () -> Unit,
    onBrowser: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var error by remember(handoff) { mutableIntStateOf(0) }
    var submitting by remember(handoff) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!submitting) onClose() },
        title = { Text(stringResource(R.string.friend_handoff_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(handoff.server.display())
                if (container.session.server != null) Text(stringResource(R.string.friend_handoff_switch))
                if (error != 0) Text(stringResource(error))
                if (error != 0 && !submitting) {
                    TextButton(onClick = onBrowser) { Text(stringResource(R.string.friend_handoff_browser)) }
                }
            }
        },
        confirmButton = {
            if (error == 0) {
                Button(enabled = !submitting, onClick = {
                    if (submitting) return@Button
                    submitting = true
                    scope.launch {
                        try {
                            val session = container.apiForHandoff(handoff.server).claimFriendHandoff(handoff.code, container.deviceName)
                            container.session.token = null
                            container.session.server = handoff.server
                            container.session.token = session.token
                            container.deviceLogs.clear()
                            container.profileChanged()
                            onAccepted()
                        } catch (failure: Exception) {
                            if (failure is CancellationException) throw failure
                            error = if ((failure as? ApiException)?.status == 404) R.string.friend_handoff_expired else R.string.friend_handoff_error
                        } finally {
                            submitting = false
                        }
                    }
                }) { Text(stringResource(R.string.friend_handoff_continue)) }
            }
        },
        dismissButton = {
            TextButton(enabled = !submitting, onClick = onClose) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}
