package com.drunkbatya.drunksettings.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.drunkbatya.drunksettings.ui.LocalSettingsStore
import com.drunkbatya.drunksettings.ui.components.AppIcon
import com.drunkbatya.drunksettings.ui.components.SettingsListItem
import com.drunkbatya.drunksettings.ui.components.SettingsScaffold
import com.drunkbatya.drunksettings.ui.data.rememberInstalledApps
import com.drunkbatya.drunksettings.ui.model.FORCE_STOP_TITLE

@Composable
fun ForceStopScreen(
    onBack: () -> Unit
) {
    val settingsStore = LocalSettingsStore.current
    val ownPackage = LocalContext.current.packageName
    val apps = rememberInstalledApps()
    val selectedAtOpen = remember { settingsStore.getForceStopPackages() }
    var selected by remember { mutableStateOf(selectedAtOpen) }
    var showSystemApps by rememberSaveable { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    SettingsScaffold(
        title = FORCE_STOP_TITLE,
        onBack = onBack,
        actions = {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(imageVector = Icons.Rounded.MoreVert, contentDescription = "Menu")
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Show system apps") },
                    onClick = {
                        showSystemApps = !showSystemApps
                        menuExpanded = false
                    },
                    trailingIcon = {
                        Checkbox(checked = showSystemApps, onCheckedChange = null)
                    }
                )
            }
        }
    ) { padding ->
        val installedApps = apps.value
        if (installedApps == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@SettingsScaffold
        }

        val visibleApps = installedApps
            .filter { it.packageName != ownPackage }
            .filter { showSystemApps || it.isUserApp || it.packageName in selectedAtOpen }
            .sortedByDescending { it.packageName in selectedAtOpen }
        LazyColumn(contentPadding = padding) {
            items(visibleApps, key = { it.packageName }) { app ->
                val checked = app.packageName in selected
                SettingsListItem(
                    title = app.label,
                    summary = app.packageName,
                    leadingContent = { AppIcon(app) },
                    trailingContent = {
                        Checkbox(checked = checked, onCheckedChange = null)
                    },
                    onClick = {
                        selected = if (checked) selected - app.packageName else selected + app.packageName
                        settingsStore.setForceStopOnLeave(app.packageName, !checked)
                    }
                )
            }
        }
    }
}
