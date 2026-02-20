package com.oklookat.spectra.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.oklookat.spectra.R
import com.oklookat.spectra.util.TvUtils

@Composable
fun AppUpdateDialog(
    versionName: String,
    changelog: String?,
    isDownloading: Boolean,
    progress: Float,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val isTv = TvUtils.isTv(LocalContext.current)
    LinearDialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        title = { Text(text = stringResource(R.string.update_available_title)) },
        content = {
            Column {
                Text(text = stringResource(R.string.update_dialog_message, versionName))
                if (!changelog.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = changelog,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isDownloading) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(text = stringResource(R.string.downloading_update))
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            if (!isDownloading) {
                AppButton(onClick = onConfirm, isTv = isTv) {
                    Text(text = stringResource(R.string.update_now))
                }
            }
        },
        dismissButton = {
            if (!isDownloading) {
                AppTextButton(onClick = onDismiss, isTv = isTv) {
                    Text(text = stringResource(R.string.later))
                }
            }
        }
    )
}

@Composable
fun ReplaceConfirmDialog(
    title: String,
    text: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val isTv = TvUtils.isTv(LocalContext.current)
    LinearDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        content = { Text(text = text) },
        confirmButton = {
            AppButton(onClick = onConfirm, isTv = isTv) {
                Text(text = stringResource(R.string.replace))
            }
        },
        dismissButton = {
            AppTextButton(onClick = onDismiss, isTv = isTv) {
                Text(text = stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun EasyImportVerifyDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val isTv = TvUtils.isTv(LocalContext.current)
    LinearDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.enable_easy_import)) },
        content = { Text(text = stringResource(R.string.easy_import_desc)) },
        confirmButton = {
            AppButton(onClick = onConfirm, isTv = isTv) {
                Text(text = stringResource(R.string.configure))
            }
        },
        dismissButton = {
            AppTextButton(onClick = onDismiss, isTv = isTv) {
                Text(text = stringResource(R.string.later))
            }
        }
    )
}

@Composable
fun AppLoadingDialog(
    message: String = stringResource(R.string.loading)
) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Row(
                modifier = Modifier.padding(24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                CircularProgressIndicator()
                Text(text = message, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
