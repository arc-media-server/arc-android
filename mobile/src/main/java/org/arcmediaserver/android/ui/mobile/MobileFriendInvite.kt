package org.arcmediaserver.android.ui.mobile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.arcmediaserver.android.AppContainer
import org.arcmediaserver.android.R
import org.arcmediaserver.android.data.ApiException
import org.arcmediaserver.android.data.FriendInvite
import org.arcmediaserver.android.data.FriendInviteLink
import org.arcmediaserver.android.data.display

@Composable
fun MobileFriendInvite(
    invite: FriendInviteLink,
    container: AppContainer,
    onClose: () -> Unit,
    onAccepted: () -> Unit,
    onBrowser: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val api = remember(invite) { container.apiForInvite(invite.server) }
    var details by remember(invite) { mutableStateOf<FriendInvite?>(null) }
    var error by remember(invite) { mutableIntStateOf(0) }
    var attempt by remember(invite) { mutableIntStateOf(0) }
    var password by remember(invite) { mutableStateOf("") }
    var submitting by remember(invite) { mutableStateOf(false) }

    LaunchedEffect(invite, attempt) {
        error = 0
        try {
            details = api.friendInvite(invite.token)
        } catch (failure: Exception) {
            if (failure is CancellationException) throw failure
            error = inviteError(failure)
        }
    }

    val friend = details
    val available = friend?.appAccept == true && error != R.string.friend_invite_unavailable
    AlertDialog(
        onDismissRequest = { if (!submitting) onClose() },
        title = { Text(stringResource(R.string.friend_invite_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (friend != null) {
                    Text(stringResource(R.string.friend_invite_server, friend.serverName.ifBlank { invite.server.host }, friend.name))
                    Text(invite.server.display())
                }
                when {
                    error != 0 -> Text(stringResource(error))
                    friend == null -> Text(stringResource(R.string.friend_invite_checking))
                    !available -> Text(stringResource(R.string.friend_invite_browser_only))
                }
                if (available) {
                    Text(stringResource(R.string.friend_invite_password))
                    if (container.session.server != null) Text(stringResource(R.string.friend_invite_switch))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it; error = 0 },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.mobile_signin_password_field)) },
                        singleLine = true,
                        enabled = !submitting,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                }
                if (!submitting) {
                    TextButton(onClick = onBrowser) { Text(stringResource(R.string.friend_invite_browser)) }
                }
            }
        },
        confirmButton = {
            if (available && friend != null) {
                Button(enabled = !submitting && password.length >= 8, onClick = {
                    if (submitting) return@Button
                    submitting = true
                    error = 0
                    scope.launch {
                        try {
                            val token = api.acceptFriendInvite(invite.token, password, container.deviceName)
                            password = ""
                            container.session.token = null
                            container.session.server = invite.server
                            container.session.serverName = friend.serverName
                            container.session.token = token
                            container.deviceLogs.clear()
                            container.profileChanged()
                            onAccepted()
                        } catch (failure: Exception) {
                            if (failure is CancellationException) throw failure
                            error = inviteError(failure)
                        } finally {
                            submitting = false
                        }
                    }
                }) { Text(stringResource(R.string.friend_invite_accept)) }
            } else if (friend == null && error == R.string.friend_invite_error) {
                Button(onClick = { attempt++ }) { Text(stringResource(R.string.friend_invite_retry)) }
            }
        },
        dismissButton = {
            TextButton(enabled = !submitting, onClick = onClose) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

private fun inviteError(failure: Exception): Int =
    if ((failure as? ApiException)?.status == 404) R.string.friend_invite_unavailable else R.string.friend_invite_error
