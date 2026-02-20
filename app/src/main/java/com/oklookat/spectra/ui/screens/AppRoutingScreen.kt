package com.oklookat.spectra.ui.screens

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.oklookat.spectra.R
import com.oklookat.spectra.ui.components.TelegramLoadingCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstalledApp(
    val packageName: String,
    val label: String,
    val icon: Drawable
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoutingScreen(
    initialSelection: Set<String>,
    onBack: () -> Unit,
    onSaveSelection: (Set<String>) -> Unit
) {
    val context = LocalContext.current
    val packageManager = context.packageManager

    // Load apps on IO thread to prevent UI hang
    val apps by produceState<List<InstalledApp>?>(initialValue = null) {
        withContext(Dispatchers.IO) {
            value = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
                .asSequence()
                .filter { it.packageName != context.packageName }
                .filter { app ->
                    // Show only apps with launcher intent or user-installed apps
                    val isSystem = app.flags and ApplicationInfo.FLAG_SYSTEM != 0
                    val hasLauncher = packageManager.getLaunchIntentForPackage(app.packageName) != null
                    hasLauncher || !isSystem
                }
                .map { app ->
                    InstalledApp(
                        packageName = app.packageName,
                        label = packageManager.getApplicationLabel(app).toString(),
                        icon = packageManager.getApplicationIcon(app)
                    )
                }
                .sortedWith(compareBy({ it.label.lowercase() }))
                .toList()
        }
    }

    var query by remember { mutableStateOf("") }
    var selectedPackages by remember(initialSelection) { mutableStateOf(initialSelection) }

    val filtered = remember(apps, query) {
        val loadedApps = apps ?: return@remember emptyList()
        if (query.isBlank()) loadedApps
        else loadedApps.filter {
            it.label.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_routing)) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            if (apps == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    TelegramLoadingCard(text = stringResource(R.string.loading_apps))
                }
            } else {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.search_apps)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    singleLine = true
                )
                Text(
                    text = stringResource(R.string.selected_apps_count, selectedPackages.size),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .padding(bottom = 8.dp)
                        .alpha(0.7f)
                )

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        val checked = app.packageName in selectedPackages
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedPackages = if (checked) selectedPackages - app.packageName
                                    else selectedPackages + app.packageName
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedPackages = if (checked) selectedPackages - app.packageName
                                    else selectedPackages + app.packageName
                                }
                            )

                            AndroidView(
                                factory = { ctx ->
                                    ImageView(ctx).apply {
                                        setImageDrawable(app.icon)
                                        scaleType = ImageView.ScaleType.FIT_CENTER
                                    }
                                },
                                update = { view -> view.setImageDrawable(app.icon) },
                                modifier = Modifier
                                    .padding(horizontal = 8.dp)
                                    .size(36.dp)
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = app.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.alpha(0.5f)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                Button(onClick = onBack, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.cancel))
                }
                Button(
                    onClick = {
                        onSaveSelection(selectedPackages)
                        onBack()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.save))
                }
            }
        }
    }
}
