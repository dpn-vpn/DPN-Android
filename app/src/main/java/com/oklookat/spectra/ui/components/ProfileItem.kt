package com.oklookat.spectra.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oklookat.spectra.R
import com.oklookat.spectra.model.Profile
import com.oklookat.spectra.util.CountryUtils

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProfileItem(
    profile: Profile,
    isSelectionMode: Boolean,
    isSelectedForDeletion: Boolean,
    isActive: Boolean,
    isTv: Boolean,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
    onEditClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onShareP2PClick: () -> Unit,
    onExportSecureClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onPingClick: () -> Unit = {}
) {
    var showItemMenu by remember { mutableStateOf(false) }
    var isFocused by remember { mutableStateOf(false) }
    
    val scale by animateFloatAsState(if (isFocused && isTv) 1.02f else 1.0f, label = "scale")
    
    // Ultra minimal colors
    val containerColor by animateColorAsState(
        targetValue = when {
            isFocused && isTv -> MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
            isSelectedForDeletion -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
            isActive -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f)
            else -> Color.Transparent // Almost invisible when inactive
        },
        label = "containerColor"
    )

    val contentColor by animateColorAsState(
        targetValue = if (isSelectedForDeletion) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
        label = "contentColor"
    )

    val border = if (isActive || (isFocused && isTv)) {
        BorderStroke(
            width = 1.dp,
            color = if (isFocused && isTv) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary
        )
    } else null

    LinearSurface(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .onFocusChanged { isFocused = it.isFocused }
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    if (isTv) showItemMenu = true
                    onLongClick()
                }
            ),
        shape = RoundedCornerShape(12.dp),
        backgroundColor = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface,
        borderColor = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Flag
            val flagEmoji = remember(profile.countryCode, profile.name) {
                CountryUtils.getFlagEmoji(profile.countryCode, profile.name)
            }
            if (flagEmoji != null) {
                Text(
                    text = flagEmoji,
                    fontSize = 24.sp,
                    modifier = Modifier.size(32.dp)
                )
            } else {
                Text(
                    text = "\uD83C\uDF10",
                    fontSize = 20.sp,
                    modifier = Modifier.size(32.dp)
                )
            }

            Spacer(modifier = Modifier.width(16.dp))

            // Center: Name & Status
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = contentColor
                    )
                    if (isActive) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
                if (profile.countryCode.isNotBlank()) {
                    Text(
                        text = profile.countryName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Right: Ping & Menu
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    if (profile.lastPing != 0L) {
                        Text(
                            text = "${profile.lastPing} ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                profile.lastPing < 0 -> MaterialTheme.colorScheme.error
                                profile.lastPing < 150 -> Color(0xFF00C853) // Green
                                profile.lastPing < 300 -> Color(0xFFFFAB00) // Amber
                                else -> MaterialTheme.colorScheme.error
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (profile.description.isNotBlank()) {
                        Text(
                            text = profile.description.trim(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!isTv) {
                    if (isSelectionMode) {
                        Checkbox(
                            checked = isSelectedForDeletion,
                            onCheckedChange = {}
                        )
                    } else {
                        IconButton(
                            onClick = { showItemMenu = true },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = "More",
                                tint = contentColor.copy(alpha = 0.6f)
                            )
                        }
                    }
                }

                ProfileDropdownMenu(
                    expanded = showItemMenu,
                    profile = profile,
                    isTv = isTv,
                    onDismiss = { showItemMenu = false },
                    onPingClick = onPingClick,
                    onEditClick = onEditClick,
                    onRefreshClick = onRefreshClick,
                    onShareP2PClick = onShareP2PClick,
                    onExportSecureClick = onExportSecureClick,
                    onDeleteClick = onDeleteClick
                )
            }
        }
    }
}


@Composable
private fun ProfileDropdownMenu(
    expanded: Boolean,
    profile: Profile,
    isTv: Boolean,
    onDismiss: () -> Unit,
    onPingClick: () -> Unit,
    onEditClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onShareP2PClick: () -> Unit,
    onExportSecureClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss
    ) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.ping)) },
            leadingIcon = { Icon(Icons.Default.Speed, contentDescription = null) },
            onClick = {
                onDismiss()
                onPingClick()
            }
        )
        if (!profile.isImported) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.edit)) },
                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                onClick = {
                    onDismiss()
                    onEditClick()
                }
            )
        }
        if (profile.isRemote && !profile.isImported) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.refresh)) },
                leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                onClick = {
                    onDismiss()
                    onRefreshClick()
                }
            )
        }
        if (!isTv) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.p2p_share)) },
                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                onClick = {
                    onDismiss()
                    onShareP2PClick()
                }
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.export_secure_dpnv)) },
            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
            onClick = {
                onDismiss()
                onExportSecureClick()
            }
        )
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text(stringResource(R.string.delete)) },
            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
            onClick = {
                onDismiss()
                onDeleteClick()
            },
            colors = MenuDefaults.itemColors(
                textColor = MaterialTheme.colorScheme.error,
                leadingIconColor = MaterialTheme.colorScheme.error
            )
        )
    }
}
