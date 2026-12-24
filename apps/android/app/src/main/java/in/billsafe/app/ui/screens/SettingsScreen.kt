package `in`.billsafe.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import `in`.billsafe.app.core.VaultState
import `in`.billsafe.app.data.CloudConfigUiState
import `in`.billsafe.app.ui.components.DarkHeroCard
import `in`.billsafe.app.ui.components.PopButton
import `in`.billsafe.app.ui.components.SectionCard
import `in`.billsafe.app.ui.components.StickerBadge
import `in`.billsafe.app.ui.components.TintedIconBadge
import `in`.billsafe.app.ui.theme.BillSafeColors

@Composable
fun SettingsScreen(
    state: VaultState,
    cloudConfig: CloudConfigUiState,
    onSaveProfile: (name: String, phone: String, email: String) -> Unit,
    onSaveGeminiKey: (String) -> Unit,
    onSignOut: () -> Unit,
    onToggleLocalPushReminders: (Boolean) -> Unit,
    onSendTestAlert: () -> Unit,
    onExportZip: () -> Unit,
    onRestoreZip: (Uri) -> Unit,
    onWipeAll: () -> Unit,
    onDeleteAccount: (password: String?, onResult: (String?) -> Unit) -> Unit,
    onOpenPrivacy: () -> Unit,
    onToggleAppLock: (Boolean) -> Unit = {},
    onSelectLanguage: (String) -> Unit = {},
    onOpenSomethingBroke: () -> Unit = {}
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
            shape = RoundedCornerShape(12.dp),
            title = { Text("Delete account & cloud data?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "This verifies your identity first, then permanently deletes your stored bill files, web & Android cloud vaults, local phone vault, and sign-in account.",
                        color = BillSafeColors.InkMuted
                    )
                    OutlinedTextField(
                        value = deletePassword,
                        onValueChange = { deletePassword = it },
                        label = { Text("Account password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!deleteError.isNullOrBlank()) {
                        Text(
                            text = deleteError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = BillSafeColors.RoseText
                        )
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
                    }
                ) {
                    Text(
                        if (deletingAccount) "Deleting…" else "Delete account",
                        color = BillSafeColors.RoseText,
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
                    }
                ) { Text("Cancel", color = BillSafeColors.Ink) }
            }
        )
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(12.dp),
            title = { Text("Delete everything on this phone?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "This removes local saved bills, photos, reminders, and analyzed products from this phone. Your cloud account stays intact.",
                    color = BillSafeColors.InkMuted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showWipeConfirm = false
                    onWipeAll()
                }) { Text("Delete local data", color = BillSafeColors.RoseText, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showWipeConfirm = false }) { Text("Cancel", color = BillSafeColors.Ink) }
            }
        )
    }

    val darkFieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = Color.White,
        unfocusedContainerColor = Color.White,
        focusedTextColor = BillSafeColors.Ink,
        unfocusedTextColor = BillSafeColors.Ink,
        focusedBorderColor = BillSafeColors.Emerald,
        unfocusedBorderColor = BillSafeColors.EmeraldBorder,
        focusedLabelColor = BillSafeColors.Emerald,
        unfocusedLabelColor = BillSafeColors.InkMuted,
        cursorColor = BillSafeColors.Emerald
    )

    val lightFieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = Color.White,
        unfocusedContainerColor = BillSafeColors.Canvas,
        focusedBorderColor = BillSafeColors.Ink,
        unfocusedBorderColor = BillSafeColors.LineStrong
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineMedium, color = BillSafeColors.Ink)
            Spacer(Modifier.height(2.dp))
            Text(
                "Manage your account, AI scanning, smart alerts, and backups.",
                style = MaterialTheme.typography.bodySmall,
                color = BillSafeColors.InkMuted
            )
        }

        // Minimal Account card (technical cloud sync config & credentials are hidden and run automatically)
        item {
            SectionCard(cornerRadius = 0.dp, popShadow = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        TintedIconBadge(
                            icon = Icons.Rounded.CloudDone,
                            background = BillSafeColors.PopLime,
                            tint = BillSafeColors.Ink,
                            size = 42.dp,
                            iconSize = 22.dp,
                            cornerRadius = 0.dp,
                            outlined = true
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cloudConfig.userIdentifier.orEmpty().ifBlank { "Your Account" },
                                style = MaterialTheme.typography.titleSmall,
                                color = BillSafeColors.Ink,
                                maxLines = 1
                            )
                            Text(
                                text = if (cloudConfig.isSyncing) "Syncing automatically…" else "Auto-sync active on your account",
                                style = MaterialTheme.typography.bodySmall,
                                color = BillSafeColors.InkMuted
                            )
                        }
                    }
                    StickerBadge(
                        text = if (cloudConfig.isSyncing) "SYNCING" else "SYNCED",
                        background = BillSafeColors.TintMint,
                        contentColor = BillSafeColors.Ink,
                        dotColor = BillSafeColors.Brand500
                    )
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign out", color = BillSafeColors.Ink, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Profile card
        item {
            DarkHeroCard(contentPadding = 18.dp) {
                Text("Your details", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                Spacer(Modifier.height(2.dp))
                Text(
                    "Auto-fills your contact info when generating Service Request PDFs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BillSafeColors.InkMuted
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = profileName,
                    onValueChange = { profileName = it },
                    label = { Text("Full name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = darkFieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = profilePhone,
                        onValueChange = { profilePhone = it },
                        label = { Text("Phone") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = darkFieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = profileEmail,
                        onValueChange = { profileEmail = it },
                        label = { Text("Email") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = darkFieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.weight(1.2f)
                    )
                }
                Spacer(Modifier.height(14.dp))
                PopButton(
                    onClick = { onSaveProfile(profileName, profilePhone, profileEmail) },
                    containerColor = BillSafeColors.Emerald,
                    contentColor = Color.White,
                    cornerRadius = 12.dp,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 11.dp)
                ) {
                    Text(
                        "Save details",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
            }
        }

        // Gemini AI Key (powers Product Analyzer + AI Vision OCR for Telugu, Hindi & Handwritten bills)
        item {
            SectionCard(cornerRadius = 0.dp, popShadow = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = BillSafeColors.Ink, modifier = Modifier.size(20.dp))
                        Text("Gemini AI Key", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                    }
                    StickerBadge(
                        text = if (cloudConfig.hasGeminiKey) "AI READY" else "ADD KEY",
                        background = if (cloudConfig.hasGeminiKey) BillSafeColors.SignalGreen else BillSafeColors.TintCream,
                        contentColor = if (cloudConfig.hasGeminiKey) Color.White else BillSafeColors.Ink,
                        dotColor = if (cloudConfig.hasGeminiKey) BillSafeColors.Brand500 else BillSafeColors.PopOrange
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Unlocks Product Analyzer and AI Deep Scan for Telugu, Hindi & handwritten bills. Saved privately on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = BillSafeColors.InkMuted
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = geminiKeyInput,
                    onValueChange = { geminiKeyInput = it },
                    label = { Text("API key") },
                    placeholder = { Text("AIza...") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = RoundedCornerShape(12.dp),
                    colors = lightFieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                PopButton(
                    onClick = { onSaveGeminiKey(geminiKeyInput) },
                    containerColor = BillSafeColors.Emerald,
                    contentColor = Color.White,
                    shadowColor = BillSafeColors.Ink,
                    cornerRadius = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Gemini key", fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        // Smart Notify Alert System
        item {
            SectionCard(cornerRadius = 0.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Smart alerts", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Notifies when warranties fade (60, 30, 14, 7, 1d), when products near completion (75%, 85%, 95%), and sends a gentle daily care nudge.",
                            style = MaterialTheme.typography.bodySmall,
                            color = BillSafeColors.InkMuted
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Switch(
                        checked = state.profile.localPushReminders,
                        onCheckedChange = onToggleLocalPushReminders,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = BillSafeColors.Ink,
                            checkedTrackColor = BillSafeColors.Brand500
                        )
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onSendTestAlert,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Send test alert", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Language, App Lock & Quick Help
        item {
            SectionCard(cornerRadius = 0.dp) {
                Text("Language · App Lock · Help", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("en" to "English", "hi" to "हिन्दी", "te" to "తెలుగు").forEach { (code, label) ->
                        val selected = cloudConfig.preferredLanguage == code
                        if (selected) {
                            Button(
                                onClick = { onSelectLanguage(code) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(label, maxLines = 1)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onSelectLanguage(code) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(label, maxLines = 1)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Device app lock", style = MaterialTheme.typography.bodyMedium, color = BillSafeColors.Ink)
                        Text(
                            "Require phone PIN/biometric when opening BillSafe.",
                            style = MaterialTheme.typography.bodySmall,
                            color = BillSafeColors.InkMuted
                        )
                    }
                    Switch(
                        checked = cloudConfig.appLockEnabled,
                        onCheckedChange = onToggleAppLock
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onOpenSomethingBroke,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Something broke? Start claim helper", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Full ZIP Backup & Restore
        item {
            SectionCard(cornerRadius = 0.dp) {
                Text("Backup & Restore", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Exports all bills, reminders, analyzed products, and every saved photo/PDF into one ZIP file (keys excluded).",
                    style = MaterialTheme.typography.bodySmall,
                    color = BillSafeColors.InkMuted
                )
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onExportZip,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BillSafeColors.Emerald, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(18.dp), tint = BillSafeColors.Mint)
                        Spacer(Modifier.width(8.dp))
                        Text("Export full backup (ZIP)", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { restorePicker.launch(arrayOf("application/zip", "application/octet-stream")) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Restore from backup (ZIP)")
                    }
                }
            }
        }

        // Reset & Account Deletion
        item {
            SectionCard(cornerRadius = 0.dp) {
                Text("Reset & account deletion", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showWipeConfirm = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = BillSafeColors.InkMuted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Clear data on this phone only", color = BillSafeColors.Ink)
                    }
                    if (cloudConfig.isSignedIn) {
                        OutlinedButton(onClick = { showDeleteAccountDialog = true }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = BillSafeColors.RoseText, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Delete account & all cloud files", color = BillSafeColors.RoseText, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Privacy
        item {
            SectionCard(
                modifier = Modifier.clickable(onClick = onOpenPrivacy),
                containerColor = BillSafeColors.TintMint,
                borderColor = BillSafeColors.EmeraldBorder,
                cornerRadius = 0.dp
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TintedIconBadge(
                        icon = Icons.Rounded.PrivacyTip,
                        background = BillSafeColors.Brand100,
                        tint = BillSafeColors.Brand700,
                        size = 40.dp,
                        iconSize = 20.dp,
                        cornerRadius = 0.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Privacy", style = MaterialTheme.typography.titleSmall, color = BillSafeColors.Ink)
                        Text("Optional Gemini AI & private account sync. API keys never leave private prefs.", style = MaterialTheme.typography.bodySmall, color = BillSafeColors.InkMuted)
                    }
                }
            }
        }
    }
}
