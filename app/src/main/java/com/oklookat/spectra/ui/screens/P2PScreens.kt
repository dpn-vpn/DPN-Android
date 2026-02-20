package com.oklookat.spectra.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.oklookat.spectra.R
import com.oklookat.spectra.util.QrUtils

@Composable
fun P2PReceiveDialog(
    url: String,
    token: String,
    isTv: Boolean = false,
    onDismiss: () -> Unit
) {
    val qrBitmap = remember(url, token) {
        QrUtils.generateQrCode("dpn://p2p?url=$url&token=$token")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.p2p_receive)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.p2p_scan_qr_desc))
                Image(
                    bitmap = qrBitmap.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.size(if (isTv) 280.dp else 220.dp)
                )
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(text = stringResource(R.string.p2p_url, url), style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = stringResource(R.string.p2p_token, token),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.p2p_same_network_info),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
fun P2PScannerDialog(
    onDismiss: () -> Unit,
    onQrScanned: (url: String, token: String) -> Unit
) {
    var url by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    val canSubmit = url.startsWith("http") && token.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.p2p_manual_input)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.p2p_url_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text(stringResource(R.string.p2p_token_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onQrScanned(url.trim(), token.trim()) },
                enabled = canSubmit
            ) {
                Text(stringResource(R.string.accept))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
fun P2PConfirmDialog(
    deviceName: String,
    payloadName: String,
    isReplace: Boolean,
    onAccept: () -> Unit,
    onReject: () -> Unit
) {
    val msgTemplate = stringResource(R.string.p2p_share_msg, deviceName, payloadName)

    AlertDialog(
        onDismissRequest = onReject,
        title = { Text(stringResource(if (isReplace) R.string.replace else R.string.accept)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(msgTemplate)

                if (isReplace) {
                    Text(
                        stringResource(R.string.p2p_replace_msg),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onAccept) {
                Text(stringResource(if (isReplace) R.string.replace else R.string.accept))
            }
        },
        dismissButton = {
            TextButton(onClick = onReject) { Text(stringResource(R.string.cancel)) }
        }
    )
}

