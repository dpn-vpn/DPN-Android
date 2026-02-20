package com.oklookat.spectra.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.oklookat.spectra.R
import com.oklookat.spectra.model.Group
import com.oklookat.spectra.model.Profile
import com.oklookat.spectra.util.TvUtils

@Composable
fun GroupDialog(
    group: Group? = null,
    onDismiss: () -> Unit,
    onConfirm: (String, String?, Boolean, Int) -> Unit,
    isNameUnique: (String) -> Boolean
) {
    var name by remember { mutableStateOf(group?.name ?: "") }
    var url by remember { mutableStateOf(group?.url ?: "") }
    var autoUpdate by remember { mutableStateOf(group?.autoUpdateEnabled ?: false) }
    var interval by remember { mutableStateOf(group?.autoUpdateIntervalMinutes?.toString() ?: "60") }

    val isNameValid = name.isNotBlank() && (group != null || isNameUnique(name))
    val isUrlValid = url.isBlank() || url.startsWith("http")
    val isIntervalValid = (interval.toIntOrNull() ?: 0) >= 15

    val isTv = TvUtils.isTv(LocalContext.current)

    LinearDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (group == null) R.string.add_group else R.string.edit))
        },
        content = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.name)) },
                    isError = !isNameValid && name.isNotEmpty(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.url_optional_remote)) },
                    isError = !isUrlValid && url.isNotEmpty(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (url.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.auto_update),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        AppSwitch(
                            checked = autoUpdate,
                            onCheckedChange = { autoUpdate = it },
                            isTv = isTv
                        )
                    }

                    if (autoUpdate) {
                        OutlinedTextField(
                            value = interval,
                            onValueChange = { if (it.all { char -> char.isDigit() }) interval = it },
                            label = { Text(stringResource(R.string.interval_minutes)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            isError = !isIntervalValid,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            AppButton(
                onClick = { onConfirm(name, url.ifBlank { null }, autoUpdate, interval.toIntOrNull() ?: 60) },
                enabled = isNameValid && isUrlValid && (!autoUpdate || isIntervalValid),
                isTv = isTv
            ) {
                Text(stringResource(if (group == null) R.string.add else R.string.save))
            }
        },
        dismissButton = {
            AppTextButton(onClick = onDismiss, isTv = isTv) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun RemoteProfileDialog(
    profile: Profile? = null,
    onDismiss: () -> Unit,
    onConfirm: (String, String, Boolean, Int, String) -> Unit,
    isNameUnique: (String) -> Boolean
) {
    var name by remember { mutableStateOf(profile?.name ?: "") }
    var url by remember { mutableStateOf(profile?.url ?: "") }
    var autoUpdate by remember { mutableStateOf(profile?.autoUpdateEnabled ?: false) }
    var interval by remember { mutableStateOf(profile?.autoUpdateIntervalMinutes?.toString() ?: "60") }
    var description by remember { mutableStateOf(profile?.description ?: "") }

    val isNameValid = name.isNotBlank() && (profile != null || isNameUnique(name))
    val isUrlValid = url.isNotBlank() && url.startsWith("http")
    val isIntervalValid = (interval.toIntOrNull() ?: 0) >= 15

    val isTv = TvUtils.isTv(LocalContext.current)

    LinearDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (profile == null) R.string.add_profile else R.string.edit))
        },
        content = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.name)) },
                    isError = !isNameValid && name.isNotEmpty(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.url)) },
                    isError = !isUrlValid && url.isNotEmpty(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.description_optional)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.auto_update),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    AppSwitch(
                        checked = autoUpdate,
                        onCheckedChange = { autoUpdate = it },
                        isTv = isTv
                    )
                }

                if (autoUpdate) {
                    OutlinedTextField(
                        value = interval,
                        onValueChange = { if (it.all { char -> char.isDigit() }) interval = it },
                        label = { Text(stringResource(R.string.interval_minutes)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = !isIntervalValid,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            AppButton(
                onClick = { onConfirm(name, url, autoUpdate, interval.toIntOrNull() ?: 60, description.trim()) },
                enabled = isNameValid && isUrlValid && (!autoUpdate || isIntervalValid),
                isTv = isTv
            ) {
                Text(stringResource(if (profile == null) R.string.add else R.string.save))
            }
        },
        dismissButton = {
            AppTextButton(onClick = onDismiss, isTv = isTv) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun LocalProfileDialog(
    profile: Profile? = null,
    initialContent: String = "",
    initialName: String = "",
    initialDescription: String = "",
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit,
    isNameUnique: (String) -> Boolean
) {
    var name by remember { mutableStateOf(initialName.ifBlank { profile?.name ?: "" }) }
    var content by remember { mutableStateOf(initialContent) }
    var description by remember { mutableStateOf(initialDescription) }
    // Fix: initialize content from initialContent if provided
    LaunchedEffect(initialContent) {
        if (initialContent.isNotEmpty() && content.isEmpty()) content = initialContent
    }
    LaunchedEffect(initialName) {
        if (initialName.isNotEmpty() && name.isEmpty()) name = initialName
    }

    val isNameValid = name.isNotBlank() && (profile != null || isNameUnique(name))
    val isContentValid = content.isNotBlank()

    val isTv = TvUtils.isTv(LocalContext.current)

    LinearDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (profile == null) R.string.add_profile else R.string.edit))
        },
        content = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.name)) },
                    isError = !isNameValid && name.isNotEmpty(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text(stringResource(R.string.configuration_json)) },
                    isError = !isContentValid && content.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 150.dp, max = 300.dp),
                    maxLines = 15
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.description_optional)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            AppButton(
                onClick = { onConfirm(name, content, description) },
                enabled = isNameValid && isContentValid,
                isTv = isTv
            ) {
                Text(stringResource(if (profile == null) R.string.add else R.string.save))
            }
        },
        dismissButton = {
            AppTextButton(onClick = onDismiss, isTv = isTv) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun DpnvPassphraseDialog(
    titleRes: Int,
    confirmRes: Int,
    showPasswordToggle: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (password: String?) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var usePassword by remember { mutableStateOf(!showPasswordToggle) }
    
    val isTv = TvUtils.isTv(LocalContext.current)
    val canSubmit = !usePassword || (password.isNotBlank() && password.trim().length >= 4)

    LinearDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes)) },
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.password_protection))
                    Switch(checked = usePassword, onCheckedChange = { usePassword = it })
                }
                
                if (usePassword) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = stringResource(R.string.dpnv_security_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            AppButton(
                onClick = { onConfirm(if (usePassword) password.trim().ifBlank { null } else null) },
                enabled = canSubmit,
                isTv = isTv
            ) {
                Text(stringResource(confirmRes))
            }
        },
        dismissButton = {
            AppTextButton(onClick = onDismiss, isTv = isTv) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun DpnvBundleExportDialog(
    defaultBundleName: String,
    onDismiss: () -> Unit,
    onConfirm: (bundleName: String, fileName: String, description: String, password: String?) -> Unit
) {
    var bundleName by remember { mutableStateOf(defaultBundleName) }
    var fileName by remember { mutableStateOf(defaultBundleName.replace(" ", "_")) }
    var description by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordEnabled by remember { mutableStateOf(false) }
    val isTv = TvUtils.isTv(LocalContext.current)
    val canSubmit = bundleName.isNotBlank() &&
        fileName.isNotBlank() &&
        (!passwordEnabled || password.trim().length >= 4)

    LinearDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.export_secure_dpnv)) },
        content = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = bundleName,
                    onValueChange = { bundleName = it },
                    label = { Text(stringResource(R.string.subscription_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text(stringResource(R.string.file_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.description_optional)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.password_protection))
                    Switch(checked = passwordEnabled, onCheckedChange = { passwordEnabled = it })
                }
                if (passwordEnabled) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            AppButton(
                onClick = {
                    onConfirm(
                        bundleName.trim(),
                        fileName.trim(),
                        description.trim(),
                        password.trim().takeIf { passwordEnabled }
                    )
                },
                enabled = canSubmit,
                isTv = isTv
            ) {
                Text(stringResource(R.string.export_dpnv_action))
            }
        },
        dismissButton = {
            AppTextButton(onClick = onDismiss, isTv = isTv) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun SubscriptionImportDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var url by remember { mutableStateOf("") }
    val isTv = TvUtils.isTv(LocalContext.current)
    val isUrlValid = url.startsWith("http")
    val canSubmit = isUrlValid

    LinearDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.from_subscription)) },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.url)) },
                    isError = !isUrlValid && url.isNotEmpty(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            AppButton(
                onClick = { onConfirm(url.trim()) },
                enabled = canSubmit,
                isTv = isTv
            ) { Text(stringResource(R.string.add)) }
        },
        dismissButton = {
            AppTextButton(onClick = onDismiss, isTv = isTv) { Text(stringResource(R.string.cancel)) }
        }
    )
}
