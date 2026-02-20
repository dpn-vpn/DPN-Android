package com.oklookat.spectra.ui.screens

import android.content.ClipDescription
import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.hilt.navigation.compose.hiltViewModel
import com.dpn.dpns.DpnsEngine
import com.oklookat.spectra.R
import com.oklookat.spectra.model.Group
import com.oklookat.spectra.model.P2PPayload
import com.oklookat.spectra.model.Profile
import com.oklookat.spectra.ui.components.*
import com.oklookat.spectra.ui.viewmodel.MainViewModel
import com.oklookat.spectra.ui.viewmodel.ProfileSort
import com.oklookat.spectra.ui.viewmodel.ProfilesViewModel
import com.oklookat.spectra.util.TvUtils
import com.oklookat.spectra.util.ConfigUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfilesScreen(
    viewModel: ProfilesViewModel = hiltViewModel(),
    mainViewModel: MainViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isTv = remember { TvUtils.isTv(context) }
    val uiState = viewModel.uiState
    val mainUiState = mainViewModel.uiState
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    
    var selectedGroupId by remember { mutableStateOf<String?>(null) }
    
    // Add imports if missing for LiquidBackground/GlassSurface (they are in ui.components.* which is valid)
    // Need to import Color for Transparent
    // import androidx.compose.ui.graphics.Color
     
    val selectedGroup = remember(selectedGroupId, uiState.groups) {
        selectedGroupId?.let { id -> uiState.groups.find { it.id == id } }
    }
    val selectedGroupIndex = remember(selectedGroupId, uiState.groups) {
        if (selectedGroupId == null) 0 else (uiState.groups.indexOfFirst { it.id == selectedGroupId } + 1).coerceAtLeast(0)
    }

    val targetGroupId = remember(selectedGroup) {
        if (selectedGroup == null || selectedGroup.isRemote) {
            Group.DEFAULT_GROUP_ID
        } else {
            selectedGroup.id
        }
    }

    LaunchedEffect(selectedGroupId) {
        if (isTv) gridState.scrollToItem(0) else listState.scrollToItem(0)
    }

    LaunchedEffect(uiState.sortOrder) {
        if (isTv) gridState.scrollToItem(0) else listState.scrollToItem(0)
    }

    var showMenu by remember { mutableStateOf(false) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var editingGroup by remember { mutableStateOf<Group?>(null) }
    var showGroupMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    
    var showAddProfileMethodDialog by remember { mutableStateOf(false) }
    var showSubscriptionDialog by remember { mutableStateOf(false) }
    var showRemoteDialog by remember { mutableStateOf(false) }
    var showLocalDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<Profile?>(null) }
    var importedContent by remember { mutableStateOf("") }
    var importedName by remember { mutableStateOf("") }
    
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    val isSelectionMode = selectedIds.isNotEmpty()

    var showP2PScanner by remember { mutableStateOf(false) }
    var p2pPayloadToSend by remember { mutableStateOf<P2PPayload?>(null) }
    var showExportDpnvDialog by remember { mutableStateOf(false) }
    var showBulkExportDialog by remember { mutableStateOf(false) }
    var showImportDpnvDialog by remember { mutableStateOf(false) }
    var pendingExportProfile by remember { mutableStateOf<Profile?>(null) }
    var pendingExportBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingExportFileName by remember { mutableStateOf("dpn_bundle") }
    var pendingImportDpnvBytes by remember { mutableStateOf<ByteArray?>(null) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            try {
                context.contentResolver.openInputStream(it)?.use { input ->
                    val bytes = input.readBytes()
                    if (DpnsEngine.looksLikeDpnv(bytes)) {
                        // Try decrypting with empty password first (no password)
                        val result = runCatching {
                            DpnsEngine.decryptAnyFromDpnvBytes(fileBytes = bytes, password = null)
                        }
                        if (result.isSuccess) {
                            val payload = result.getOrNull()
                             if (payload != null) {
                                 when (payload) {
                                     is DpnsEngine.DecryptedPayload.Profile -> {
                                         val baseName = payload.payload.profileName.ifBlank {
                                             ConfigUtils.extractRemark(payload.payload.profileContent) ?: "Imported Profile"
                                         }
                                         val finalName = generateUniqueName(baseName, uiState.profiles.map { p -> p.name }.toSet())
                                         viewModel.saveLocalProfile(
                                             existing = null,
                                             name = finalName,
                                             content = payload.payload.profileContent,
                                             groupId = targetGroupId,
                                             isImported = true
                                         ) {
                                             Toast.makeText(context, context.getString(R.string.subscription_imported), Toast.LENGTH_SHORT).show()
                                         }
                                     }
                                     is DpnsEngine.DecryptedPayload.Bundle -> {
                                         val items = payload.payload.profiles.map { it.name to it.content }
                                         viewModel.importSecureBundle(
                                             bundleName = payload.payload.bundleName,
                                             description = payload.payload.description,
                                             profiles = items
                                         ) {
                                             Toast.makeText(context, context.getString(R.string.subscription_imported), Toast.LENGTH_SHORT).show()
                                         }
                                     }
                                 }
                             } else {
                                  pendingImportDpnvBytes = bytes
                                  showImportDpnvDialog = true
                             }
                        } else {
                            pendingImportDpnvBytes = bytes
                            showImportDpnvDialog = true
                        }
                    } else {
                        importedContent = bytes.toString(Charsets.UTF_8)
                        editingProfile = null
                        showLocalDialog = true
                    }
                }
            } catch (_: Exception) {
                Toast.makeText(context, context.getString(R.string.failed_to_read_file), Toast.LENGTH_SHORT).show()
            }
        }
    }
    val exportFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val bytes = pendingExportBytes
        if (uri != null && bytes != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(bytes)
                } ?: error("Failed to open output stream")
            }.onSuccess {
                Toast.makeText(context, context.getString(R.string.export_success), Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, context.getString(R.string.export_failed), Toast.LENGTH_SHORT).show()
            }
        }
        pendingExportBytes = null
        pendingExportFileName = "dpn_bundle"
    }

    BackHandler(isSelectionMode) {
        selectedIds = emptySet()
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    
    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            ProfilesTopBar(
                isSelectionMode = isSelectionMode,
                selectedCount = selectedIds.size,
                selectedGroup = selectedGroup,
                groups = uiState.groups,
                selectedGroupIndex = selectedGroupIndex,
                isTv = isTv,
                scrollBehavior = scrollBehavior,
                onClearSelection = { selectedIds = emptySet() },
                onDeleteSelection = {
                    viewModel.deleteProfiles(selectedIds)
                    selectedIds = emptySet()
                },
                onGroupClick = { index ->
                    selectedGroupId = if (index == 0) null else uiState.groups.getOrNull(index - 1)?.id
                },
                onAddGroupClick = {
                    editingGroup = null
                    showGroupDialog = true
                },
                onGroupMenuClick = { showGroupMenu = true },
                onShowGroupMenu = showGroupMenu,
                onDismissGroupMenu = { showGroupMenu = false },
                onShareGroup = {
                    selectedGroup?.let { group ->
                        p2pPayloadToSend = if (group.isRemote) {
                            P2PPayload(
                                group = group,
                                groupProfiles = null
                            )
                        } else {
                            val groupProfiles = uiState.profiles
                                .filter { it.groupId == group.id }
                                .map { it to viewModel.getProfileContent(it) }
                            
                            P2PPayload(
                                group = group,
                                groupProfiles = groupProfiles
                            )
                        }
                        showP2PScanner = true
                    }
                },
                onEditGroup = {
                    editingGroup = selectedGroup
                    showGroupDialog = true
                },
                onRefresh = { viewModel.refresh(selectedGroup?.id) },
                onDeleteGroup = { viewModel.deleteGroup(selectedGroup!!.id) },
                onPingAll = { viewModel.measureAllPings(selectedGroup?.id) },
                onExportSelection = { showBulkExportDialog = true },
                onShowSortMenu = { showSortMenu = true },
                onAddProfileClick = { showMenu = true }
            )
        },
        floatingActionButton = {
            if (!isTv && !isSelectionMode) {
                ProfilesFab(
                    onShowMenu = { showMenu = true },
                    showMenu = showMenu,
                    onDismissMenu = { showMenu = false },
                    onP2PReceive = { mainViewModel.startP2PServer() },
                    onAddGroup = {
                        editingGroup = null
                        showGroupDialog = true
                    },
                    onAddProfile = {
                        showAddProfileMethodDialog = true
                    }
                )
            }
        }
    ) { padding ->
        val filteredProfiles = remember(selectedGroup, uiState.profiles, uiState.sortOrder, uiState.selectedProfileId) {
            val baseList = if (selectedGroup == null) uiState.profiles
            else uiState.profiles.filter { it.groupId == selectedGroup.id }

            val sorted = when (uiState.sortOrder) {
                ProfileSort.AS_IS -> baseList
                ProfileSort.BY_NAME_ASC -> baseList.sortedBy { it.name.lowercase() }
                ProfileSort.BY_NAME_DESC -> baseList.sortedByDescending { it.name.lowercase() }
                ProfileSort.BY_PING_ASC -> baseList.sortedWith(compareBy<Profile> { 
                    if (it.lastPing < 0) Long.MAX_VALUE else it.lastPing 
                }.thenBy { it.name.lowercase() })
                ProfileSort.BY_PING_DESC -> baseList.sortedWith(compareByDescending<Profile> { 
                    if (it.lastPing < 0) -1L else it.lastPing 
                }.thenBy { it.name.lowercase() })
            }

            val activeId = uiState.selectedProfileId
            val active = sorted.firstOrNull { it.id == activeId } ?: return@remember sorted
            listOf(active) + sorted.filterNot { it.id == active.id }
        }

        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = { viewModel.refresh(selectedGroup?.id) },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (uiState.isSubscriptionImporting) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    TelegramLoadingCard(text = stringResource(R.string.subscription_importing))
                }
            } else if (filteredProfiles.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.padding(32.dp)
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(80.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(40.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Text(
                            stringResource(R.string.no_profiles_yet),
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            stringResource(R.string.no_profiles_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { showAddProfileMethodDialog = true },
                            modifier = Modifier.padding(top = 8.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.add_profile))
                        }
                    }
                }
            } else {
                if (isTv) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(items = filteredProfiles, key = { it.id }) { profile ->
                            ProfileItem(
                                profile = profile,
                                isSelectionMode = isSelectionMode,
                                isSelectedForDeletion = selectedIds.contains(profile.id),
                                isActive = uiState.selectedProfileId == profile.id,
                                isTv = true,
                                onLongClick = {
                                    if (!isSelectionMode) selectedIds = setOf(profile.id)
                                },
                                onClick = {
                                    if (isSelectionMode) {
                                        selectedIds = if (selectedIds.contains(profile.id)) {
                                            selectedIds - profile.id
                                        } else {
                                            selectedIds + profile.id
                                        }
                                    } else {
                                        viewModel.selectProfile(profile.id)
                                    }
                                },
                                onEditClick = {
                                    editingProfile = profile
                                    importedContent = ""
                                    if (profile.isRemote) {
                                        showRemoteDialog = true
                                    } else {
                                        showLocalDialog = true
                                    }
                                },
                                onRefreshClick = {
                                    viewModel.refreshRemoteProfiles(setOf(profile.id))
                                },
                                onShareP2PClick = {
                                    p2pPayloadToSend = P2PPayload(
                                        profile = profile,
                                        profileContent = viewModel.getProfileContent(profile)
                                    )
                                    showP2PScanner = true
                                },
                                onExportSecureClick = {
                                    pendingExportProfile = profile
                                    showExportDpnvDialog = true
                                },
                                onDeleteClick = {
                                    viewModel.deleteProfiles(setOf(profile.id))
                                },
                                onPingClick = {
                                    viewModel.measurePing(profile)
                                }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(items = filteredProfiles, key = { it.id }) { profile ->
                            ProfileItem(
                                profile = profile,
                                isSelectionMode = isSelectionMode,
                                isSelectedForDeletion = selectedIds.contains(profile.id),
                                isActive = uiState.selectedProfileId == profile.id,
                                isTv = false,
                                onLongClick = {
                                    if (!isSelectionMode) selectedIds = setOf(profile.id)
                                },
                                onClick = {
                                    if (isSelectionMode) {
                                        selectedIds = if (selectedIds.contains(profile.id)) {
                                            selectedIds - profile.id
                                        } else {
                                            selectedIds + profile.id
                                        }
                                    } else {
                                        viewModel.selectProfile(profile.id)
                                    }
                                },
                                onEditClick = {
                                    editingProfile = profile
                                    importedContent = ""
                                    if (profile.isRemote) {
                                        showRemoteDialog = true
                                    } else {
                                        showLocalDialog = true
                                    }
                                },
                                onRefreshClick = {
                                    viewModel.refreshRemoteProfiles(setOf(profile.id))
                                },
                                onShareP2PClick = {
                                    p2pPayloadToSend = P2PPayload(
                                        profile = profile,
                                        profileContent = viewModel.getProfileContent(profile)
                                    )
                                    showP2PScanner = true
                                },
                                onExportSecureClick = {
                                    pendingExportProfile = profile
                                    showExportDpnvDialog = true
                                },
                                onDeleteClick = {
                                    viewModel.deleteProfiles(setOf(profile.id))
                                },
                                onPingClick = {
                                    viewModel.measurePing(profile)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSortMenu) {
        if (isTv) {
            SortDialog(
                selectedSort = uiState.sortOrder,
                onSortSelected = { viewModel.setSortOrder(it) },
                onDismiss = { showSortMenu = false }
            )
        } else {
            SortBottomSheet(
                selectedSort = uiState.sortOrder,
                onSortSelected = { viewModel.setSortOrder(it) },
                onDismiss = { showSortMenu = false }
            )
        }
    }

    if (isTv && showMenu) {
        TvAddMenu(
            onDismiss = { showMenu = false },
            onP2PReceive = { 
                showMenu = false
                mainViewModel.startP2PServer() 
            },
            onAddGroup = {
                showMenu = false
                editingGroup = null
                showGroupDialog = true
            },
            onAddProfile = {
                showMenu = false
                showAddProfileMethodDialog = true
            }
        )
    }

    if (showAddProfileMethodDialog) {
        AddProfileMethodDialog(
            isTv = isTv,
            onDismiss = { showAddProfileMethodDialog = false },
            onAddSubscription = {
                showAddProfileMethodDialog = false
                showSubscriptionDialog = true
            },
            onAddRemote = {
                showAddProfileMethodDialog = false
                editingProfile = null
                showRemoteDialog = true
            },
            onImportFile = {
                showAddProfileMethodDialog = false
                filePicker.launch("*/*")
            },
            onImportClipboard = {
                showAddProfileMethodDialog = false
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                val hasText = clipboard?.primaryClipDescription?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true ||
                    clipboard?.primaryClipDescription?.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML) == true
                val clipText = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                if (hasText && !clipText.isNullOrBlank()) {
                    val baseName = ConfigUtils.extractRemark(clipText)?.ifBlank { null } ?: "Imported Profile"
                    val finalName = generateUniqueName(baseName, uiState.profiles.map { p -> p.name }.toSet())
                    viewModel.saveLocalProfile(
                        existing = null,
                        name = finalName,
                        content = clipText,
                        groupId = targetGroupId
                    ) {
                        Toast.makeText(context, context.getString(R.string.profile_added, finalName), Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(context, context.getString(R.string.clipboard_empty), Toast.LENGTH_SHORT).show()
                }
            },
            onAddManual = {
                showAddProfileMethodDialog = false
                editingProfile = null
                showAddProfileMethodDialog = false
                editingProfile = null
                importedContent = ""
                importedName = ""
                showLocalDialog = true
            }
        )
    }

    if (showSubscriptionDialog) {
        SubscriptionImportDialog(
            onDismiss = { showSubscriptionDialog = false },
            onConfirm = { url ->
                viewModel.addSubscription(url) { ok ->
                    Toast.makeText(
                        context,
                        if (ok) context.getString(R.string.subscription_imported) else context.getString(R.string.subscription_import_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                showSubscriptionDialog = false
            }
        )
    }

    if (showExportDpnvDialog && pendingExportProfile != null) {
        DpnvPassphraseDialog(
            titleRes = R.string.export_secure_dpnv,
            confirmRes = R.string.export_dpnv_action,
            showPasswordToggle = true,
            onDismiss = {
                showExportDpnvDialog = false
                pendingExportProfile = null
            },
            onConfirm = { password ->
                val profile = pendingExportProfile ?: return@DpnvPassphraseDialog
                val content = viewModel.getProfileContent(profile)
                if (content.isNullOrBlank()) {
                    Toast.makeText(context, context.getString(R.string.export_failed), Toast.LENGTH_SHORT).show()
                } else {
                    runCatching {
                        DpnsEngine.encryptBundleToDpnvBytes(
                            payload = DpnsEngine.SecureBundlePayload(
                                bundleName = profile.name,
                                description = profile.description,
                                profiles = listOf(
                                    DpnsEngine.SecureBundleItem(
                                        name = profile.name,
                                        content = content,
                                        description = profile.description
                                    )
                                )
                            ),
                            password = password?.toCharArray()
                        )
                    }.onSuccess { bytes ->
                        pendingExportBytes = bytes
                        pendingExportFileName = profile.name
                        exportFilePicker.launch("${pendingExportFileName}.dpnv")
                    }.onFailure {
                        Toast.makeText(context, context.getString(R.string.export_failed), Toast.LENGTH_SHORT).show()
                    }
                }
                showExportDpnvDialog = false
                pendingExportProfile = null
            }
        )
    }

    if (showImportDpnvDialog && pendingImportDpnvBytes != null) {
        DpnvPassphraseDialog(
            titleRes = R.string.import_dpnv_title,
            confirmRes = R.string.import_dpnv_action,
            onDismiss = {
                showImportDpnvDialog = false
                pendingImportDpnvBytes = null
            },
            onConfirm = { password ->
                val bytes = pendingImportDpnvBytes ?: return@DpnvPassphraseDialog
                runCatching {
                    DpnsEngine.decryptAnyFromDpnvBytes(
                        fileBytes = bytes,
                        password = password?.toCharArray()
                    )
                }.onSuccess { payload ->
                    when (payload) {
                        is DpnsEngine.DecryptedPayload.Profile -> {
                            val baseName = payload.payload.profileName.ifBlank {
                                ConfigUtils.extractRemark(payload.payload.profileContent) ?: "Imported Profile"
                            }
                            val finalName = generateUniqueName(baseName, uiState.profiles.map { p -> p.name }.toSet())
                            viewModel.saveLocalProfile(
                                existing = null,
                                name = finalName,
                                content = payload.payload.profileContent,
                                groupId = targetGroupId,
                                isImported = true
                            ) {
                                Toast.makeText(context, context.getString(R.string.subscription_imported), Toast.LENGTH_SHORT).show()
                            }
                        }
                        is DpnsEngine.DecryptedPayload.Bundle -> {
                            val items = payload.payload.profiles.map { it.name to it.content }
                            viewModel.importSecureBundle(
                                bundleName = payload.payload.bundleName,
                                description = payload.payload.description,
                                profiles = items
                            ) {
                                Toast.makeText(context, context.getString(R.string.subscription_imported), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }.onFailure {
                    Toast.makeText(context, context.getString(R.string.invalid_or_wrong_password), Toast.LENGTH_SHORT).show()
                }
                showImportDpnvDialog = false
                pendingImportDpnvBytes = null
            }
        )
    }

    if (showBulkExportDialog && selectedIds.isNotEmpty()) {
        val selectedProfiles = uiState.profiles.filter { it.id in selectedIds }
        DpnvBundleExportDialog(
            defaultBundleName = "DPN_Subscription_${selectedProfiles.size}",
            onDismiss = { showBulkExportDialog = false },
            onConfirm = { bundleName, fileName, description, password ->
                val bundleItems = selectedProfiles.mapNotNull { profile ->
                    val content = viewModel.getProfileContent(profile)
                    if (content.isNullOrBlank()) null
                    else DpnsEngine.SecureBundleItem(
                        name = profile.name,
                        content = content,
                        description = profile.description
                    )
                }
                if (bundleItems.isEmpty()) {
                    Toast.makeText(context, context.getString(R.string.export_failed), Toast.LENGTH_SHORT).show()
                } else {
                    runCatching {
                        DpnsEngine.encryptBundleToDpnvBytes(
                            payload = DpnsEngine.SecureBundlePayload(
                                bundleName = bundleName,
                                description = description,
                                profiles = bundleItems
                            ),
                            password = password?.toCharArray()
                        )
                    }.onSuccess { bytes ->
                        pendingExportBytes = bytes
                        pendingExportFileName = fileName.ifBlank { "dpn_bundle" }
                        exportFilePicker.launch("${pendingExportFileName}.dpnv")
                        selectedIds = emptySet()
                    }.onFailure {
                        Toast.makeText(context, context.getString(R.string.export_failed), Toast.LENGTH_SHORT).show()
                    }
                }
                showBulkExportDialog = false
            }
        )
    }

    if (showGroupDialog) {
        GroupDialog(
            group = editingGroup,
            onDismiss = { 
                showGroupDialog = false
                editingGroup = null
            },
            onConfirm = { name, url, autoUpdate, interval ->
                viewModel.saveGroup(editingGroup, name, url, autoUpdate, interval) {
                    showGroupDialog = false
                    editingGroup = null
                }
            },
            isNameUnique = { name -> 
                uiState.groups.none { it.name == name && it.id != editingGroup?.id } 
            }
        )
    }

    if (mainUiState.isP2PServerRunning && mainUiState.p2pServerUrl != null && mainUiState.p2pServerToken != null) {
        P2PReceiveDialog(
            url = mainUiState.p2pServerUrl,
            token = mainUiState.p2pServerToken,
            isTv = isTv,
            onDismiss = { mainViewModel.stopP2PServer() }
        )
    }

    if (showP2PScanner) {
        P2PScannerDialog(
            onDismiss = { 
                showP2PScanner = false
                p2pPayloadToSend = null
            },
            onQrScanned = { url, token ->
                p2pPayloadToSend?.let { payload ->
                    mainViewModel.sendP2PPayload(url, token, payload)
                }
                showP2PScanner = false
                p2pPayloadToSend = null
            }
        )
    }

    mainUiState.p2pPayloadToAccept?.let { payload ->
        P2PConfirmDialog(
            deviceName = payload.deviceName,
            payloadName = if (payload.profile != null) payload.profile.name else payload.group?.name ?: "Unknown",
            isReplace = mainUiState.showP2PReplaceDialog,
            onAccept = { mainViewModel.acceptP2PPayload() },
            onReject = { mainViewModel.rejectP2PPayload() }
        )
    }

    if (showRemoteDialog) {
        RemoteProfileDialog(
            profile = editingProfile,
            onDismiss = { 
                showRemoteDialog = false
                editingProfile = null
            },
            onConfirm = { name, url, autoUpdate, interval, description ->
                viewModel.saveRemoteProfile(editingProfile, name, url, autoUpdate, interval, description, targetGroupId) {
                    showRemoteDialog = false
                    editingProfile = null
                }
            },
            isNameUnique = { name -> 
                uiState.profiles.none { it.name == name && it.id != editingProfile?.id } 
            }
        )
    }

    if (showLocalDialog) {
        val initialContent = importedContent.ifEmpty {
            editingProfile?.let { viewModel.getProfileContent(it) } ?: ""
        }
        
        LocalProfileDialog(
            profile = editingProfile,
            initialContent = initialContent,
            initialName = importedName,
            initialDescription = editingProfile?.description ?: "",
            onDismiss = { 
                showLocalDialog = false
                editingProfile = null
                importedContent = ""
            },
            onConfirm = { name, content, description ->
                viewModel.saveLocalProfile(editingProfile, name, content, description, targetGroupId) {
                    showLocalDialog = false
                    editingProfile = null
                    editingProfile = null
                    importedContent = ""
                    importedName = ""
                }
            },
            isNameUnique = { name -> 
                uiState.profiles.none { it.name == name && it.id != editingProfile?.id } 
            }
        )
    }
    
}

@Composable
fun SortDialog(
    selectedSort: ProfileSort,
    onSortSelected: (ProfileSort) -> Unit,
    onDismiss: () -> Unit
) {
    val isTv = TvUtils.isTv(LocalContext.current)
    LinearDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sort)) },
        content = {
            Column {
                ProfileSort.entries.forEach { sort ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { 
                                onSortSelected(sort)
                                onDismiss()
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedSort == sort,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(
                                selectedColor = MaterialTheme.colorScheme.primary,
                                unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(sort.labelResId))
                    }
                }
            }
        },
        confirmButton = {
            AppTextButton(onClick = onDismiss, isTv = isTv) { 
                Text(stringResource(R.string.cancel)) 
            }
        }
    )
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortBottomSheet(
    selectedSort: ProfileSort,
    onSortSelected: (ProfileSort) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null
    ) {
        LinearSurface(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(modifier = Modifier.padding(bottom = 32.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(32.dp)
                            .height(4.dp)
                            .background(
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                CircleShape
                            )
                    )
                }
                
                Text(
                    stringResource(R.string.sort),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                
                ProfileSort.entries.forEach { sort ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSortSelected(sort)
                                onDismiss()
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedSort == sort,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(
                                selectedColor = MaterialTheme.colorScheme.primary,
                                unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = stringResource(sort.labelResId),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        }
    }
}

private fun generateUniqueName(baseName: String, existingNames: Set<String>): String {
    if (baseName !in existingNames) return baseName
    var index = 2
    while (true) {
        val candidate = "$baseName ($index)"
        if (candidate !in existingNames) return candidate
        index++
    }
}
