package com.oklookat.spectra.ui.screens

import android.content.Intent
import androidx.compose.foundation.interaction.MutableInteractionSource
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oklookat.spectra.R
import com.oklookat.spectra.ui.components.LinearSurface
import com.oklookat.spectra.ui.viewmodel.HomeUiState
import com.oklookat.spectra.util.CountryUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    uiState: HomeUiState,
    onToggleVpn: (Boolean) -> Unit,
    onPingSelected: () -> Unit,
    onRefreshConnectedInfo: () -> Unit,
    onAutoConnectChange: (Boolean) -> Unit,
    onCancelAutoConnect: () -> Unit
) {
    val selected = uiState.profiles.find { it.id == uiState.selectedProfileId }
    val circleGradient = when {
        uiState.isAutoConnecting -> Brush.linearGradient(listOf(Color(0xFFFFB74D), Color(0xFFFF9800)))
        uiState.isVpnEnabled -> Brush.linearGradient(listOf(Color(0xFF66BB6A), Color(0xFF43A047)))
        else -> Brush.linearGradient(listOf(Color(0xFF42A5F5), Color(0xFF1E88E5)))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Connection Mode Tabs (Linear)
            if (!uiState.isVpnEnabled) {
                LinearSurface(shape = RoundedCornerShape(50)) {
                    Row(modifier = Modifier.padding(4.dp)) {
                        val isAuto = uiState.autoConnectBest
                        val isManual = !uiState.autoConnectBest

                        // Manual Tab
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (isManual) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f) else Color.Transparent)
                                .clickable {
                                    onAutoConnectChange(false)
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                stringResource(R.string.manual_mode),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface 
                            )
                        }
                        
                        // Auto Tab
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (isAuto) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f) else Color.Transparent)
                                .clickable {
                                    onAutoConnectChange(true)
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.AutoAwesome, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    stringResource(R.string.auto_mode),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }

                    }
                }
            } else {
                Spacer(Modifier.height(20.dp))
            }

            // Main Connection Ring (Linear)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(200.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onToggleVpn(!uiState.isVpnEnabled) }
            ) {
                // Outer Ripple/Glow (Animated)
                if (uiState.isVpnEnabled) {
                    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
                    val scale by infiniteTransition.animateFloat(
                        initialValue = 1f,
                        targetValue = 1.2f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1000),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "scale"
                    )
                    
                    Box(
                        modifier = Modifier
                            .size(200.dp)
                            .scale(scale)
                            .alpha(0.2f)
                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                    )
                }

                // Main Button
                LinearSurface(
                    modifier = Modifier.size(160.dp),
                    shape = CircleShape,
                    backgroundColor = if (uiState.isVpnEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    borderColor = if (uiState.isVpnEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    borderWidth = 4.dp
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Outlined.PowerSettingsNew,
                                contentDescription = stringResource(R.string.connection),
                                modifier = Modifier.size(48.dp),
                                tint = if (uiState.isVpnEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface 
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (uiState.isVpnEnabled) stringResource(R.string.connected) else stringResource(R.string.disconnected),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (uiState.isVpnEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (uiState.isAutoConnecting || uiState.isBackgroundScanRunning) {
                LinearSurface(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (uiState.isAutoConnecting) {
                                stringResource(
                                    R.string.auto_connect_scanning_progress,
                                    uiState.scannedCount,
                                    uiState.totalCount
                                )
                            } else {
                                stringResource(
                                    R.string.auto_connect_background_progress,
                                    uiState.scannedCount,
                                    uiState.totalCount
                                )
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (uiState.isAutoConnecting) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurface
                        )
                        if (uiState.currentTestingName != null) {
                            Text(
                                text = stringResource(R.string.testing_profile, uiState.currentTestingName!!),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onCancelAutoConnect) {
                            Text(stringResource(R.string.cancel_auto_connect_scan))
                        }
                    }
                }
            }

            // Traffic Stats (Linear)
            AnimatedVisibility(visible = uiState.isVpnEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    LinearSurface(modifier = Modifier.weight(1f)) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Outlined.CloudDownload, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(4.dp))
                            Text(formatBytes(uiState.downloadBytes), fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.download), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    LinearSurface(modifier = Modifier.weight(1f)) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Outlined.CloudUpload, null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.height(4.dp))
                            Text(formatBytes(uiState.uploadBytes), fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.upload), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // Connected Profile Detail (Linear)
            if (selected != null) {
                LinearSurface(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.active), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(selected.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                if (selected.countryName.isNotBlank() && selected.countryName != "Unknown") {
                                    Text(
                                        text = selected.countryName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.location_not_detected_tap),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            val flagEmoji = CountryUtils.getFlagEmoji(selected.countryCode, selected.name)
                            if (flagEmoji != null) {
                                Text(
                                    text = flagEmoji,
                                    fontSize = 22.sp,
                                    modifier = Modifier
                                        .clickable { onRefreshConnectedInfo() }
                                )
                            } else {
                                Text(
                                    text = "\uD83C\uDF10",
                                    fontSize = 20.sp,
                                    modifier = Modifier
                                        .clickable { onRefreshConnectedInfo() }
                                )
                            }
                        }
                        
                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                        
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Speed, null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (selected.lastPing > 0) "${selected.lastPing} ms" else stringResource(R.string.ping_unknown),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.clickable { onRefreshConnectedInfo() }
                            )
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = onPingSelected) { 
                                Text(stringResource(R.string.ping_selected)) 
                            }
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun ClickableLinkText(text: String) {
    val context = LocalContext.current
    var pendingUrl by remember { mutableStateOf<String?>(null) }
    val linkColor = MaterialTheme.colorScheme.primary
    val annotated = remember(text, linkColor) { buildLinkAnnotatedText(text, linkColor) }

    ClickableText(
        text = annotated,
        style = MaterialTheme.typography.bodyMedium,
        onClick = { offset ->
            val link = annotated.getStringAnnotations("URL", offset, offset).firstOrNull()?.item
            if (!link.isNullOrBlank()) pendingUrl = link
        }
    )

    if (pendingUrl != null) {
        val url = pendingUrl!!
        AlertDialog(
            onDismissRequest = { pendingUrl = null },
            title = { Text(stringResource(R.string.open_link)) },
            text = { Text(url) },
            confirmButton = {
                TextButton(onClick = {
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        // ignore
                    }
                    pendingUrl = null
                }) { Text(stringResource(R.string.open)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingUrl = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

private fun buildLinkAnnotatedText(input: String, linkColor: Color): androidx.compose.ui.text.AnnotatedString {
    return buildAnnotatedString {
        val urlRegex = "(https?://[\\w-]+(\\.[\\w-]+)+(/[#?]?.*)?)".toRegex()
        var lastIndex = 0
        val matches = urlRegex.findAll(input)
        
        for (match in matches) {
            val start = match.range.first
            val end = match.range.last + 1
            
            if (start > lastIndex) {
                 append(input.substring(lastIndex, start))
            }
            
            pushStringAnnotation(tag = "URL", annotation = match.value)
            withStyle(style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) {
                append(match.value)
            }
            pop()
            
            lastIndex = end
        }
        
        if (lastIndex < input.length) {
            append(input.substring(lastIndex))
        }
    }
}

private fun formatBytes(bytes: Long): String {
    val kb = 1024.0
    val mb = kb * 1024
    val gb = mb * 1024
    return when {
        bytes >= gb -> String.format("%.2f GB", bytes / gb)
        bytes >= mb -> String.format("%.2f MB", bytes / mb)
        bytes >= kb -> String.format("%.1f KB", bytes / kb)
        else -> "$bytes B"
    }
}
