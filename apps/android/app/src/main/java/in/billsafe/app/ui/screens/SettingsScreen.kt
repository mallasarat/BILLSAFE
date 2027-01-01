package `in`.billsafe.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import `in`.billsafe.app.core.DateUtilsIst
import `in`.billsafe.app.core.VaultState
import `in`.billsafe.app.data.CloudConfigUiState
import `in`.billsafe.app.notifications.DeadlineReminderWorker
import java.time.ZoneId
import `in`.billsafe.app.ui.components.PillBadge
import `in`.billsafe.app.ui.components.PopButton
import `in`.billsafe.app.ui.components.SectionCard
import `in`.billsafe.app.ui.theme.BillSafeColors
import `in`.billsafe.app.ui.theme.BillSafeRadius
import `in`.billsafe.app.ui.theme.BillSafeSpacing

@Composable
fun SettingsScreen(
    state: VaultState,
    cloudConfig: CloudConfigUiState,
    onSaveProfile: (name: String, phone: String, email: String) -> Unit,
    onSaveGeminiKey: (String) -> Unit,
    onSignOut: () -> Unit,
    onToggleLocalPushReminders: (Boolean) -> Unit,
    onUpdateTimezone: (String) -> Unit = {},
    onSendTestAlert: () -> Unit,
    onExportZip: () -> Unit,
    onRestoreZip: (Uri) -> Unit,
    onWipeAll: () -> Unit,
    onDeleteAccount: (password: String?, onResult: (String?) -> Unit) -> Unit,
    onOpenPrivacy: () -> Unit,
    onToggleAppLock: (Boolean) -> Unit = {},
    onSelectLanguage: (String) -> Unit = {},
    onOpenSomethingBroke: () -> Unit = {},
    onOpenGstinTool: () -> Unit = {},
    onOpenLifespanTool: () -> Unit = {},
    onOpenComplaintTool: () -> Unit = {},
    onOpenGuides: () -> Unit = {}
) {
    var profileName by remember(state.profile.name) { mutableStateOf(state.profile.name) }
    var profilePhone by remember(state.profile.phone) { mutableStateOf(state.profile.phone) }
    var profileEmail by remember(state.profile.email) { mutableStateOf(state.profile.email) }

    var geminiKeyInput by remember(cloudConfig.geminiApiKey) { mutableStateOf(cloudConfig.geminiApiKey) }
    var showWipeConfirm by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }
    var deleteError by remember { mutableStateOf<String?>(null) }
    var deletingAccount by remember { mutableStateOf(false) }

    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onRestoreZip(uri)
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = Color.White,
        unfocusedContainerColor = BillSafeColors.Canvas,
        focusedBorderColor = BillSafeColors.Ink,
        unfocusedBorderColor = BillSafeColors.ControlBorder.copy(alpha = 0.55f)
    )
    val fieldShape = RoundedCornerShape(BillSafeRadius.Control)

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!deletingAccount) {
                    showDeleteAccountDialog = false
                    deletePassword = ""
                    deleteError = null
                }
            },
            containerColor = Color.White,
            shape = RoundedCornerShape(BillSafeRadius.Card),
            title = { Text("Delete account and cloud data?", style = MaterialTheme.typography.headlineMedium, color = BillSafeColors.Ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "This permanently removes your stored bill files, synced data, phone vault, and account.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = BillSafeColors.InkMuted
                    )
                    OutlinedTextField(
                        value = deletePassword,
                        onValueChange = { deletePassword = it },
                        label = { Text("Account password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        shape = fieldShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!deleteError.isNullOrBlank()) {
                        Text(deleteError!!, style = MaterialTheme.typography.bodySmall, color = BillSafeColors.SignalRed)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !deletingAccount,
                    onClick = {
                        deletingAccount = true
                        deleteError = null
                        onDeleteAccount(deletePassword.takeIf { it.isNotBlank() }) { err ->
                            deletingAccount = false
                            if (err == null) {
                                showDeleteAccountDialog = false
                                deletePassword = ""
                            } else {
                                deleteError = err
                            }
                        }
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        if (deletingAccount) "Deleting…" else "Delete account",
                        color = BillSafeColors.SignalRed,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !deletingAccount,
                    onClick = {
                        showDeleteAccountDialog = false
                        deletePassword = ""
                        deleteError = null
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Cancel", color = BillSafeColors.Ink) }
            }
        )
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(BillSafeRadius.Card),
            title = { Text("Delete data on this phone?", style = MaterialTheme.typography.headlineMedium, color = BillSafeColors.Ink) },
            text = {
                Text(
                    "This removes all saved bills, photos and reminders from this phone. Export a backup first if you need them.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = BillSafeColors.InkMuted
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showWipeConfirm = false
                        onWipeAll()
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Delete local data", color = BillSafeColors.SignalRed, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showWipeConfirm = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Cancel", color = BillSafeColors.Ink) }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(
            start = BillSafeSpacing.md,
            end = BillSafeSpacing.md,
            top = BillSafeSpacing.md,
            bottom = 104.dp
        ),
        verticalArrangement = Arrangement.spacedBy(BillSafeSpacing.md)
    ) {
        item {
            Column {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineLarge,
                    color = BillSafeColors.Ink,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Reminders, backup, language and privacy.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = BillSafeColors.InkMuted
                )
            }
        }

        // Honest Offline / Sync status card
        item {
            SectionCard(contentPadding = 20.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = if (cloudConfig.isSignedIn) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = if (cloudConfig.isSignedIn) BillSafeColors.Emerald else BillSafeColors.InkMuted,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (cloudConfig.isSignedIn) {
                                    cloudConfig.userIdentifier.orEmpty().ifBlank { "Account signed in" }
                                } else {
                                    "Offline on this phone"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = BillSafeColors.Ink
                            )
                            Text(
                                text = when {
                                    cloudConfig.isSyncing -> "Backing up…"
                                    cloudConfig.isSignedIn && cloudConfig.pendingRemoteDeleteCount > 0 ->
                                        "${cloudConfig.pendingRemoteDeleteCount} cloud update(s) pending"
                                    cloudConfig.isSignedIn && !cloudConfig.syncStatusMessage.isNullOrBlank() &&
                                        cloudConfig.syncStatusMessage.contains("fail", ignoreCase = true) ->
                                        cloudConfig.syncStatusMessage
                                    cloudConfig.isSignedIn && !cloudConfig.lastSyncIso.isNullOrBlank() ->
                                        "Last backed up: ${cloudConfig.lastSyncIso.take(16).replace('T', ' ')}"
                                    cloudConfig.isSignedIn -> "Cloud backup connected (not yet synced)"
                                    else -> "Your bills stay private on this device"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = BillSafeColors.InkMuted
                            )
                        }
                    }
                    val syncFailed = cloudConfig.isSignedIn &&
                        !cloudConfig.syncStatusMessage.isNullOrBlank() &&
                        cloudConfig.syncStatusMessage.contains("fail", ignoreCase = true)
                    val syncPending = cloudConfig.isSignedIn && cloudConfig.pendingRemoteDeleteCount > 0
                    val syncConfirmed = cloudConfig.isSignedIn && !cloudConfig.isSyncing &&
                        !syncFailed && !syncPending && !cloudConfig.lastSyncIso.isNullOrBlank()
                    PillBadge(
                        text = when {
                            cloudConfig.isSyncing -> "Syncing"
                            syncFailed -> "Failed"
                            syncPending -> "Pending"
                            syncConfirmed -> "Backed up"
                            cloudConfig.isSignedIn -> "Connected"
                            else -> "Offline"
                        },
                        background = when {
                            syncFailed -> BillSafeColors.SignalRedSoft
                            syncPending -> BillSafeColors.WarningSoft
                            syncConfirmed -> BillSafeColors.EmeraldSoft
                            else -> BillSafeColors.UnknownSoft
                        },
                        border = when {
                            syncFailed -> BillSafeColors.SignalRedBorder
                            syncPending -> BillSafeColors.WarningBorder
                            syncConfirmed -> BillSafeColors.EmeraldBorder
                            else -> BillSafeColors.UnknownBorder
                        },
                        contentColor = when {
                            syncFailed -> BillSafeColors.SignalRed
                            syncPending -> BillSafeColors.WarningText
                            syncConfirmed -> BillSafeColors.Emerald
                            else -> BillSafeColors.UnknownText
                        }
                    )
                }
                if (cloudConfig.isSignedIn) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(BillSafeRadius.Control),
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sign out", color = BillSafeColors.Ink)
                    }
                }
            }
        }

        // Reminders
        item {
            val context = LocalContext.current
            val osNotifEnabled = DeadlineReminderWorker.areNotificationsEnabled(context)
            val activeZone = DateUtilsIst.resolveZoneId(state.profile.timezone).id
            val deviceZone = DateUtilsIst.resolveZoneId(ZoneId.systemDefault().id).id
            SectionCard(contentPadding = 20.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Reminders", style = MaterialTheme.typography.titleLarge, color = BillSafeColors.Ink)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Alerts before warranties end, return windows close, or complaint replies are due.",
                            style = MaterialTheme.typography.bodySmall,
                            color = BillSafeColors.InkMuted
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = state.profile.localPushReminders,
                        onCheckedChange = onToggleLocalPushReminders,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = BillSafeColors.Primary
                        )
                    )
                }
                if (state.profile.localPushReminders && !osNotifEnabled) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Notifications are turned off in Android settings, so alerts cannot appear.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BillSafeColors.SignalRed
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            }
                            runCatching { context.startActivity(intent) }
                        },
                        shape = RoundedCornerShape(BillSafeRadius.Control),
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Open notification settings", color = BillSafeColors.Ink)
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onSendTestAlert,
                    shape = RoundedCornerShape(BillSafeRadius.Control),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                ) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Send test notification", color = BillSafeColors.Ink)
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = BillSafeColors.LineSoft)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Date & reminder timezone: $activeZone",
                    style = MaterialTheme.typography.titleSmall,
                    color = BillSafeColors.Ink
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BillSafeSpacing.sm)
                ) {
                    val tzOptions = buildList {
                        add(DateUtilsIst.IST_ZONE.id to "India (IST)")
                        if (deviceZone != DateUtilsIst.IST_ZONE.id) add(deviceZone to deviceZone)
                    }
                    tzOptions.forEach { (tzId, label) ->
                        val selected = activeZone == tzId
                        if (selected) {
                            PopButton(
                                onClick = { onUpdateTimezone(tzId) },
                                containerColor = BillSafeColors.Primary,
                                contentColor = BillSafeColors.Ink,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onUpdateTimezone(tzId) },
                                shape = RoundedCornerShape(BillSafeRadius.Control),
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text(label, color = BillSafeColors.Ink, maxLines = 1)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Limitations: alerts run locally via Android's background scheduler (no cloud push or email server). Battery saver rules or force-closing the app can delay delivery.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BillSafeColors.InkMuted
                )
            }
        }

        // Language & App Lock
        item {
            SectionCard(contentPadding = 20.dp) {
                Text("Language and lock", style = MaterialTheme.typography.titleLarge, color = BillSafeColors.Ink)
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(BillSafeSpacing.sm)
                ) {
                    listOf("en" to "English", "hi" to "हिन्दी", "te" to "తెలుగు").forEach { (code, label) ->
                        val selected = cloudConfig.preferredLanguage == code
                        if (selected) {
                            PopButton(
                                onClick = { onSelectLanguage(code) },
                                containerColor = BillSafeColors.Primary,
                                contentColor = BillSafeColors.Ink,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onSelectLanguage(code) },
                                shape = RoundedCornerShape(BillSafeRadius.Control),
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text(label, color = BillSafeColors.Ink, maxLines = 1)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = BillSafeColors.LineSoft)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("App lock", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                        Text("Ask for phone PIN or fingerprint on open", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
                    }
                    Switch(
                        checked = cloudConfig.appLockEnabled,
                        onCheckedChange = onToggleAppLock,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = BillSafeColors.Primary
                        )
                    )
                }
            }
        }

        // Backup & Restore
        item {
            SectionCard(contentPadding = 20.dp) {
                Text("Backup and restore", style = MaterialTheme.typography.titleLarge, color = BillSafeColors.Ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Save all bills, reminders and photos into one ZIP file. API keys are never included.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BillSafeColors.InkMuted
                )
                Spacer(Modifier.height(12.dp))
                PopButton(
                    onClick = onExportZip,
                    containerColor = BillSafeColors.Primary,
                    contentColor = BillSafeColors.Ink,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Export backup (ZIP)", style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { restorePicker.launch(arrayOf("application/zip", "application/octet-stream")) },
                    shape = RoundedCornerShape(BillSafeRadius.Control),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Restore backup (ZIP)", color = BillSafeColors.Ink)
                }
            }
        }

        // Helpful tools (kept neatly off Home)
        item {
            SectionCard(contentPadding = 20.dp) {
                Text("Tools and guides", style = MaterialTheme.typography.titleLarge, color = BillSafeColors.Ink)
                Spacer(Modifier.height(8.dp))
                SettingsLinkRow("Get claim help", "Warranty check and complaint draft", Icons.Rounded.Description, onOpenSomethingBroke)
                HorizontalDivider(color = BillSafeColors.LineSoft)
                SettingsLinkRow("Brand contacts (16)", "Support phones and emails", Icons.AutoMirrored.Rounded.MenuBook, onOpenGuides)
                HorizontalDivider(color = BillSafeColors.LineSoft)
                SettingsLinkRow("Repair vs replace", "Compare a repair quote with bill price", Icons.Rounded.Build, onOpenLifespanTool)
                HorizontalDivider(color = BillSafeColors.LineSoft)
                SettingsLinkRow("Complaint letter PDF", "Build a notice for seller or brand", Icons.Rounded.Description, onOpenComplaintTool)
                HorizontalDivider(color = BillSafeColors.LineSoft)
                SettingsLinkRow("Check shop GST", "Verify format and check digit offline", Icons.Rounded.VerifiedUser, onOpenGstinTool)
            }
        }

        // Your details (for PDFs)
        item {
            SectionCard(contentPadding = 20.dp) {
                Text("Your details", style = MaterialTheme.typography.titleLarge, color = BillSafeColors.Ink)
                Spacer(Modifier.height(2.dp))
                Text(
                    "Used to pre-fill complaint letters and proof PDFs (you can hide them before sharing).",
                    style = MaterialTheme.typography.bodySmall,
                    color = BillSafeColors.InkMuted
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = profileName,
                    onValueChange = { profileName = it },
                    label = { Text("Full name") },
                    singleLine = true,
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = profilePhone,
                        onValueChange = { profilePhone = it },
                        label = { Text("Phone") },
                        singleLine = true,
                        shape = fieldShape,
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = profileEmail,
                        onValueChange = { profileEmail = it },
                        label = { Text("Email") },
                        singleLine = true,
                        shape = fieldShape,
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.weight(1.2f)
                    )
                }
                Spacer(Modifier.height(12.dp))
                PopButton(
                    onClick = { onSaveProfile(profileName, profilePhone, profileEmail) },
                    containerColor = BillSafeColors.Secondary,
                    contentColor = BillSafeColors.Ink,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save details", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Optional AI bill scan key
        item {
            SectionCard(contentPadding = 20.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Optional AI bill scan", style = MaterialTheme.typography.titleLarge, color = BillSafeColors.Ink)
                    PillBadge(
                        text = if (cloudConfig.hasGeminiKey) "Added" else "Optional",
                        background = if (cloudConfig.hasGeminiKey) BillSafeColors.EmeraldSoft else BillSafeColors.UnknownSoft,
                        border = if (cloudConfig.hasGeminiKey) BillSafeColors.EmeraldBorder else BillSafeColors.UnknownBorder,
                        contentColor = if (cloudConfig.hasGeminiKey) BillSafeColors.Emerald else BillSafeColors.UnknownText
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Only needed if you want extra help reading handwritten, Hindi or Telugu bills. Your key stays in private storage on this phone (excluded from ZIP backups), but when a key is added, bill images — which may contain names, addresses, phone numbers and GSTINs — are sent to Google's Gemini API for reading.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BillSafeColors.InkMuted
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = geminiKeyInput,
                    onValueChange = { geminiKeyInput = it },
                    label = { Text("Gemini API key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { onSaveGeminiKey(geminiKeyInput) },
                    shape = RoundedCornerShape(BillSafeRadius.Control),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Save key", color = BillSafeColors.Ink)
                }
            }
        }

        // Privacy & Delete
        item {
            SectionCard(
                modifier = Modifier.clickable(onClick = onOpenPrivacy),
                contentPadding = 20.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.PrivacyTip, contentDescription = null, tint = BillSafeColors.Emerald)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Privacy", style = MaterialTheme.typography.titleLarge, color = BillSafeColors.Ink)
                        Text("No ads, no tracking. Offline-first by default.", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
                    }
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = BillSafeColors.InkMuted, modifier = Modifier.size(18.dp))
                }
            }
        }

        item {
            SectionCard(contentPadding = 20.dp) {
                Text("Reset data", style = MaterialTheme.typography.titleLarge, color = BillSafeColors.Ink)
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { showWipeConfirm = true },
                    shape = RoundedCornerShape(BillSafeRadius.Control),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = BillSafeColors.InkMuted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Clear data on this phone", color = BillSafeColors.Ink)
                }
                if (cloudConfig.isSignedIn) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { showDeleteAccountDialog = true },
                        shape = RoundedCornerShape(BillSafeRadius.Control),
                        border = androidx.compose.foundation.BorderStroke(1.dp, BillSafeColors.SignalRedBorder),
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = BillSafeColors.SignalRed, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Delete account and cloud files", color = BillSafeColors.SignalRed, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsLinkRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = BillSafeColors.Ink, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
        }
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = BillSafeColors.InkMuted, modifier = Modifier.size(18.dp))
    }
}
