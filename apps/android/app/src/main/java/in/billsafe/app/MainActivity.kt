package `in`.billsafe.app

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import `in`.billsafe.app.core.MaintenancePresets
import `in`.billsafe.app.ui.BillSafeViewModel
import `in`.billsafe.app.ui.IncomingSharePayload
import `in`.billsafe.app.ui.components.BillSafeMark
import `in`.billsafe.app.ui.components.GlassGlowBackdrop
import `in`.billsafe.app.ui.navigation.BOTTOM_NAV_ITEMS
import `in`.billsafe.app.ui.navigation.BillSafeRoutes
import `in`.billsafe.app.ui.navigation.BottomNavItem
import `in`.billsafe.app.ui.screens.AddAssetScreen
import `in`.billsafe.app.ui.screens.AssetDetailScreen
import `in`.billsafe.app.ui.screens.BrandGuideDetailScreen
import `in`.billsafe.app.ui.screens.BrandGuideListScreen
import `in`.billsafe.app.ui.screens.CameraScanScreen
import `in`.billsafe.app.ui.screens.ClaimsScreen
import `in`.billsafe.app.ui.screens.ComplaintToolScreen
import `in`.billsafe.app.ui.screens.GstinToolScreen
import `in`.billsafe.app.ui.screens.HomeScreen
import `in`.billsafe.app.ui.screens.LifespanToolScreen
import `in`.billsafe.app.ui.screens.OnboardingScreen
import `in`.billsafe.app.ui.screens.PrivacyScreen
import `in`.billsafe.app.ui.screens.SettingsScreen
import `in`.billsafe.app.ui.screens.ShowProofScreen
import `in`.billsafe.app.ui.screens.SomethingBrokeScreen
import `in`.billsafe.app.ui.screens.VaultScreen
import `in`.billsafe.app.ui.theme.BillSafeColors
import `in`.billsafe.app.ui.theme.BillSafeMotion
import `in`.billsafe.app.ui.theme.BillSafeRadius
import `in`.billsafe.app.ui.theme.BillSafeTheme
import `in`.billsafe.app.ui.theme.rememberReducedMotion

class MainActivity : ComponentActivity() {
    private val viewModel: BillSafeViewModel by viewModels()

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* no-op */ }

    private var appUnlocked by mutableStateOf(true)

    private val deviceCredentialLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            appUnlocked = result.resultCode == Activity.RESULT_OK
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        handleShareIntent(intent)

        if (viewModel.cloudSettings.value.appLockEnabled) {
            appUnlocked = false
            promptDeviceUnlock()
        }

        setContent {
            val lockSettings by viewModel.cloudSettings.collectAsState()
            BillSafeTheme {
                if (!appUnlocked && lockSettings.appLockEnabled) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(BillSafeColors.Canvas),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Text("BillSafe is locked", style = MaterialTheme.typography.titleLarge, color = BillSafeColors.Ink)
                            Text(
                                "Verify your phone PIN, pattern, or biometric to open your vault.",
                                style = MaterialTheme.typography.bodySmall,
                                color = BillSafeColors.InkMuted
                            )
                            androidx.compose.material3.Button(onClick = ::promptDeviceUnlock) {
                                Text("Unlock")
                            }
                        }
                    }
                } else {
                    BillSafeRootApp(
                        viewModel = viewModel,
                        onRequestNotificationPermission = ::requestNotificationPermissionIfNeeded
                    )
                }
            }
        }
    }

    private fun promptDeviceUnlock() {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km == null || !km.isDeviceSecure) {
            appUnlocked = true
            return
        }
        @Suppress("DEPRECATION")
        val confirmIntent = km.createConfirmDeviceCredentialIntent(
            "Unlock BillSafe",
            "Verify your device lock to view your bills and warranties."
        )
        if (confirmIntent != null) {
            deviceCredentialLauncher.launch(confirmIntent)
        } else {
            appUnlocked = true
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val title = intent.getStringExtra(Intent.EXTRA_SUBJECT)
            ?: intent.getStringExtra(Intent.EXTRA_TITLE)
            ?: ""
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: ""
        val streamUri: Uri? = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }) ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        if (title.isNotBlank() || text.isNotBlank() || streamUri != null) {
            viewModel.setIncomingShare(IncomingSharePayload(title, text, streamUri))
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BillSafeRootApp(
    viewModel: BillSafeViewModel,
    onRequestNotificationPermission: () -> Unit
) {
    val navController = rememberNavController()
    val state by viewModel.vaultState.collectAsState()
    val storageIssue by viewModel.storageIssue.collectAsState()
    val cloudConfig by viewModel.cloudSettings.collectAsState()
    val sharedPayload by viewModel.incomingShare.collectAsState()
    val capturedUri by viewModel.pendingCapturedUri.collectAsState()
    val toastEvent by viewModel.toastEvent.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val reducedMotion = rememberReducedMotion()
    val uiPrefs = remember(context) { context.getSharedPreferences("billsafe_ui_prefs", Context.MODE_PRIVATE) }
    var onboardingSeen by remember { mutableStateOf(uiPrefs.getBoolean("onboarding_seen", false)) }

    if (!onboardingSeen && state.assets.isEmpty() && sharedPayload == null) {
        OnboardingScreen(
            onFinish = {
                uiPrefs.edit().putBoolean("onboarding_seen", true).apply()
                onboardingSeen = true
            }
        )
        return
    }

    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomChrome = BOTTOM_NAV_ITEMS.any { it.route == currentRoute }

    LaunchedEffect(sharedPayload) {
        if (sharedPayload != null && currentRoute != BillSafeRoutes.ADD) {
            navController.navigate(BillSafeRoutes.ADD) { launchSingleTop = true }
        }
    }

    LaunchedEffect(toastEvent) {
        val ev = toastEvent ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = ev.message,
            actionLabel = ev.actionLabel,
            duration = if (ev.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) {
            ev.onAction?.invoke()
        }
        viewModel.clearMessage()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        GlassGlowBackdrop(modifier = Modifier.fillMaxSize())
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.statusBars,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = if (showBottomChrome) 68.dp else 16.dp, start = 16.dp, end = 16.dp)
                ) { data ->
                    Snackbar(
                        snackbarData = data,
                        shape = RoundedCornerShape(10.dp),
                        containerColor = BillSafeColors.Ink,
                        contentColor = Color.White,
                        actionColor = BillSafeColors.Primary
                    )
                }
            },
            topBar = {
                if (showBottomChrome) {
                    Column(modifier = Modifier.fillMaxWidth().background(BillSafeColors.HeaderGlass)) {
                        TopAppBar(
                            title = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    BillSafeMark(size = 28.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = "BillSafe",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = BillSafeColors.Ink
                                    )
                                }
                            },
                            actions = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(end = 20.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .background(
                                                if (cloudConfig.isSyncing) BillSafeColors.WarningText else BillSafeColors.Emerald,
                                                androidx.compose.foundation.shape.CircleShape
                                            )
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            cloudConfig.isSyncing -> "Syncing"
                                            cloudConfig.isSignedIn -> "Synced"
                                            else -> "Offline"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BillSafeColors.InkMuted
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(BillSafeColors.LineSoft)
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = if (showBottomChrome) {
                    Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding())
                } else {
                    Modifier.fillMaxSize()
                }
            ) {
                val screenMs = if (reducedMotion) 0 else BillSafeMotion.SCREEN_MS
                NavHost(
                    navController = navController,
                    startDestination = BillSafeRoutes.HOME,
                    enterTransition = {
                        fadeIn(animationSpec = tween(screenMs, easing = FastOutSlowInEasing)) +
                            slideInVertically(
                                animationSpec = tween(screenMs, easing = FastOutSlowInEasing),
                                initialOffsetY = { if (reducedMotion) 0 else it / 100 }
                            )
                    },
                    exitTransition = {
                        fadeOut(animationSpec = tween(if (reducedMotion) 0 else 140, easing = FastOutSlowInEasing))
                    },
                    popEnterTransition = {
                        fadeIn(animationSpec = tween(screenMs, easing = FastOutSlowInEasing)) +
                            slideInVertically(
                                animationSpec = tween(screenMs, easing = FastOutSlowInEasing),
                                initialOffsetY = { if (reducedMotion) 0 else it / 100 }
                            )
                    },
                    popExitTransition = {
                        fadeOut(animationSpec = tween(if (reducedMotion) 0 else 140, easing = FastOutSlowInEasing))
                    }
                ) {
                    composable(BillSafeRoutes.HOME) {
                        HomeScreen(
                            state = state,
                            onAddClick = { navController.navigate(BillSafeRoutes.ADD) },
                            onOpenVault = {
                                navController.navigate(BillSafeRoutes.VAULT) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onToggleLifecycle = viewModel::toggleLifecycleDone,
                            onSnoozeLifecycle = { id -> viewModel.snoozeLifecycle(id, 1L) },
                            onEnableNotifications = {
                                onRequestNotificationPermission()
                                viewModel.toggleLocalPushReminders(true)
                            },
                            onOpenAsset = { id -> navController.navigate(BillSafeRoutes.assetDetail(id)) },
                            onShowProof = { id -> navController.navigate(BillSafeRoutes.showProof(id)) },
                            onSomethingBroke = { id ->
                                if (id != null) navController.navigate(BillSafeRoutes.somethingBroke(id))
                                else navController.navigate(BillSafeRoutes.SOMETHING_BROKE)
                            }
                        )
                    }

                    composable(BillSafeRoutes.VAULT) {
                        VaultScreen(
                            state = state,
                            onOpenAsset = { id -> navController.navigate(BillSafeRoutes.assetDetail(id)) },
                            onShowProof = { id -> navController.navigate(BillSafeRoutes.showProof(id)) },
                            onAddClick = { navController.navigate(BillSafeRoutes.ADD) }
                        )
                    }

                    composable(BillSafeRoutes.ADD) {
                        AddAssetScreen(
                            sharedPayload = sharedPayload,
                            capturedUri = capturedUri,
                            geminiApiKey = cloudConfig.geminiApiKey,
                            remindersEnabled = state.profile.localPushReminders,
                            onConsumeCapturedUri = { viewModel.consumeCapturedUri() },
                            onOpenCameraScan = { navController.navigate(BillSafeRoutes.CAMERA_SCAN) },
                            onConsumeShare = { viewModel.consumeIncomingShare() },
                            onNotify = viewModel::showMessage,
                            onCheckDuplicate = viewModel::findDuplicateMatch,
                            onEnableNotifications = {
                                onRequestNotificationPermission()
                                viewModel.toggleLocalPushReminders(true)
                            },
                            onOpenSavedAsset = { assetId ->
                                navController.navigate(BillSafeRoutes.assetDetail(assetId)) {
                                    popUpTo(BillSafeRoutes.VAULT)
                                }
                            },
                            onUndoSavedAsset = { assetId, onUndone ->
                                viewModel.deleteAsset(assetId) { onUndone() }
                            },
                            onSave = { name, brand, category, seller, invNo, gstin, pDate, amountPaise, wMonths, serial, notes, source, uri, rot, presetIds, onSavedId ->
                                val presets = presetIds.mapNotNull { pid -> MaintenancePresets.ALL.firstOrNull { it.id == pid } }
                                viewModel.addAsset(
                                    name, brand, category, seller, invNo, gstin, pDate, amountPaise,
                                    wMonths, serial, notes, source, uri, rot, presets
                                ) { assetId ->
                                    onSavedId(assetId)
                                }
                            }
                        )
                    }

                    composable(BillSafeRoutes.CAMERA_SCAN) {
                        CameraScanScreen(
                            onBack = { navController.popBackStack() },
                            onBillCaptured = { uri ->
                                viewModel.setCapturedUri(uri)
                                navController.popBackStack()
                            },
                            onUploadFallback = { navController.popBackStack() },
                            onNotify = viewModel::showMessage
                        )
                    }

                    composable(
                        route = BillSafeRoutes.EDIT_ASSET,
                        arguments = listOf(navArgument("assetId") { type = NavType.StringType })
                    ) { entry ->
                        val assetId = entry.arguments?.getString("assetId").orEmpty()
                        val existing = state.assets.firstOrNull { it.id == assetId }
                        AddAssetScreen(
                            existingAsset = existing,
                            capturedUri = capturedUri,
                            geminiApiKey = cloudConfig.geminiApiKey,
                            onConsumeCapturedUri = { viewModel.consumeCapturedUri() },
                            onOpenCameraScan = { navController.navigate(BillSafeRoutes.CAMERA_SCAN) },
                            onBack = { navController.popBackStack() },
                            onNotify = viewModel::showMessage,
                            onCheckDuplicate = viewModel::findDuplicateMatch,
                            onSave = { name, brand, category, seller, invNo, gstin, pDate, amountPaise, wMonths, serial, notes, _, uri, rot, _, onSavedId ->
                                viewModel.updateAsset(
                                    assetId = assetId,
                                    name = name,
                                    brand = brand,
                                    category = category,
                                    sellerName = seller,
                                    invoiceNumber = invNo,
                                    gstin = gstin,
                                    purchaseDate = pDate,
                                    amountPaise = amountPaise,
                                    warrantyMonths = wMonths,
                                    serialNumber = serial,
                                    notes = notes,
                                    newAttachmentUri = uri,
                                    rotationDegrees = rot
                                ) {
                                    onSavedId(assetId)
                                    navController.popBackStack()
                                }
                            }
                        )
                    }

                    composable(BillSafeRoutes.CLAIMS) {
                        ClaimsScreen(
                            state = state,
                            onOpenAsset = { id -> navController.navigate(BillSafeRoutes.assetDetail(id)) },
                            onShowProof = { id -> navController.navigate(BillSafeRoutes.showProof(id)) },
                            onStartClaim = { aid ->
                                if (aid != null) navController.navigate(BillSafeRoutes.somethingBroke(aid))
                                else navController.navigate(BillSafeRoutes.SOMETHING_BROKE)
                            },
                            onOpenGuides = { navController.navigate(BillSafeRoutes.GUIDES) },
                            onOpenComplaintTool = { navController.navigate(BillSafeRoutes.TOOL_COMPLAINT) }
                        )
                    }

                    composable(BillSafeRoutes.SETTINGS) {
                        SettingsScreen(
                            state = state,
                            cloudConfig = cloudConfig,
                            onSaveProfile = viewModel::updateUserProfile,
                            onSaveGeminiKey = viewModel::saveGeminiKey,
                            onSignOut = viewModel::supabaseSignOut,
                            onToggleLocalPushReminders = { enabled ->
                                if (enabled) onRequestNotificationPermission()
                                viewModel.toggleLocalPushReminders(enabled)
                            },
                            onUpdateTimezone = viewModel::updateTimezone,
                            onSendTestAlert = {
                                onRequestNotificationPermission()
                                viewModel.sendTestAlert()
                            },
                            onExportZip = { viewModel.exportAndShareVaultZip(context) },
                            onRestoreZip = viewModel::restoreBackupZip,
                            onWipeAll = viewModel::wipeAllData,
                            onDeleteAccount = viewModel::deleteAccountAndData,
                            onOpenPrivacy = { navController.navigate(BillSafeRoutes.PRIVACY) },
                            onToggleAppLock = viewModel::setAppLockEnabled,
                            onSelectLanguage = viewModel::setPreferredLanguage,
                            onOpenSomethingBroke = { navController.navigate(BillSafeRoutes.SOMETHING_BROKE) },
                            onOpenGstinTool = { navController.navigate(BillSafeRoutes.TOOL_GSTIN) },
                            onOpenLifespanTool = { navController.navigate(BillSafeRoutes.TOOL_LIFESPAN) },
                            onOpenComplaintTool = { navController.navigate(BillSafeRoutes.TOOL_COMPLAINT) },
                            onOpenGuides = { navController.navigate(BillSafeRoutes.GUIDES) }
                        )
                    }

                    composable(
                        route = BillSafeRoutes.ASSET_DETAIL,
                        arguments = listOf(navArgument("assetId") { type = NavType.StringType })
                    ) { entry ->
                        val assetId = entry.arguments?.getString("assetId").orEmpty()
                        AssetDetailScreen(
                            assetId = assetId,
                            state = state,
                            onBack = { navController.popBackStack() },
                            onEdit = { id -> navController.navigate(BillSafeRoutes.editAsset(id)) },
                            onShowProof = { id -> navController.navigate(BillSafeRoutes.showProof(id)) },
                            onSomethingBroke = { id -> navController.navigate(BillSafeRoutes.somethingBroke(id)) },
                            onEnableNotifications = {
                                onRequestNotificationPermission()
                                viewModel.toggleLocalPushReminders(true)
                            },
                            onDelete = { id -> viewModel.deleteAsset(id) { navController.popBackStack() } },
                            onDeleteAttachment = viewModel::deleteAttachment,
                            onToggleLifecycle = viewModel::toggleLifecycleDone,
                            onAddReturnWindow = viewModel::addReturnWindow,
                            onSaveComplaint = viewModel::saveComplaint,
                            onOpenGuide = { slug -> navController.navigate(BillSafeRoutes.guideDetail(slug)) },
                            onOpenAttachment = { path, mime -> viewModel.openFile(path, mime, context) },
                            onShareAttachment = { path, mime -> viewModel.shareExistingFile(path, mime, context) }
                        )
                    }

                    composable(
                        route = BillSafeRoutes.SHOW_PROOF,
                        arguments = listOf(navArgument("assetId") { type = NavType.StringType })
                    ) { entry ->
                        val assetId = entry.arguments?.getString("assetId").orEmpty()
                        ShowProofScreen(
                            assetId = assetId,
                            state = state,
                            onBack = { navController.popBackStack() },
                            onCopy = { label, text -> viewModel.copyToClipboard(label, text) },
                            onNotify = viewModel::showMessage
                        )
                    }

                    composable(BillSafeRoutes.TOOL_GSTIN) {
                        GstinToolScreen(onBack = { navController.popBackStack() })
                    }

                    composable(BillSafeRoutes.TOOL_LIFESPAN) {
                        LifespanToolScreen(
                            assets = state.assets,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(BillSafeRoutes.TOOL_COMPLAINT) {
                        ComplaintToolScreen(
                            state = state,
                            onBack = { navController.popBackStack() },
                            onGeneratePdf = { input -> viewModel.generateAndShareComplaintPdf(input, context) }
                        )
                    }

                    composable(BillSafeRoutes.SOMETHING_BROKE) {
                        SomethingBrokeScreen(
                            state = state,
                            onOpenAsset = { id -> navController.navigate(BillSafeRoutes.assetDetail(id)) },
                            onCopy = { label, text -> viewModel.copyToClipboard(label, text) },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = BillSafeRoutes.SOMETHING_BROKE_WITH_ASSET,
                        arguments = listOf(navArgument("assetId") { type = NavType.StringType })
                    ) { entry ->
                        val assetId = entry.arguments?.getString("assetId").orEmpty()
                        SomethingBrokeScreen(
                            state = state,
                            initialAssetId = assetId,
                            onOpenAsset = { id -> navController.navigate(BillSafeRoutes.assetDetail(id)) },
                            onCopy = { label, text -> viewModel.copyToClipboard(label, text) },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(BillSafeRoutes.GUIDES) {
                        BrandGuideListScreen(
                            onBack = { navController.popBackStack() },
                            onOpenGuide = { slug -> navController.navigate(BillSafeRoutes.guideDetail(slug)) }
                        )
                    }

                    composable(
                        route = BillSafeRoutes.GUIDE_DETAIL,
                        arguments = listOf(navArgument("slug") { type = NavType.StringType })
                    ) { entry ->
                        val slug = entry.arguments?.getString("slug").orEmpty()
                        BrandGuideDetailScreen(
                            slug = slug,
                            onCopy = { label, text -> viewModel.copyToClipboard(label, text) },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(BillSafeRoutes.PRIVACY) {
                        PrivacyScreen(onBack = { navController.popBackStack() })
                    }
                }
            }
        }

        if (showBottomChrome) {
            FloatingBottomDock(
                currentRoute = currentRoute,
                onNavigate = { route ->
                    navController.navigate(route) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
            )
        }

        // Offline-first: open directly to Home (zero forced splash delay).
        if (!storageIssue.isNullOrBlank()) {
            AlertDialog(
                onDismissRequest = viewModel::clearStorageIssue,
                containerColor = Color.White,
                shape = RoundedCornerShape(8.dp),
                title = { Text("Storage notice", style = MaterialTheme.typography.titleLarge, color = BillSafeColors.Ink) },
                text = { Text(storageIssue!!, color = BillSafeColors.InkMuted) },
                confirmButton = {
                    TextButton(onClick = viewModel::clearStorageIssue) {
                        Text("OK", color = BillSafeColors.Ink, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    }
}

@Composable
private fun FloatingBottomDock(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val home = BOTTOM_NAV_ITEMS.first { it.route == BillSafeRoutes.HOME }
    val vault = BOTTOM_NAV_ITEMS.first { it.route == BillSafeRoutes.VAULT }
    val claims = BOTTOM_NAV_ITEMS.first { it.route == BillSafeRoutes.CLAIMS }
    val settings = BOTTOM_NAV_ITEMS.first { it.route == BillSafeRoutes.SETTINGS }
    val addSelected = currentRoute == BillSafeRoutes.ADD

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(BillSafeColors.BottomBarGlass)
            .navigationBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(BillSafeColors.LineSoft)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DockTab(item = home, selected = currentRoute == home.route, onClick = { onNavigate(home.route) }, modifier = Modifier.weight(1f))
            DockTab(item = vault, selected = currentRoute == vault.route, onClick = { onNavigate(vault.route) }, modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .size(48.dp)
                    .clip(RoundedCornerShape(BillSafeRadius.Control))
                    .background(if (addSelected) BillSafeColors.SurfaceMuted else BillSafeColors.Vermilion)
                    .border(
                        1.dp,
                        if (addSelected) BillSafeColors.Ink else BillSafeColors.Vermilion,
                        RoundedCornerShape(BillSafeRadius.Control)
                    )
                    .clickable { onNavigate(BillSafeRoutes.ADD) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (addSelected) Icons.Rounded.Close else Icons.Rounded.Add,
                    contentDescription = "Add bill",
                    tint = if (addSelected) BillSafeColors.Ink else Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            DockTab(item = claims, selected = currentRoute == claims.route, onClick = { onNavigate(claims.route) }, modifier = Modifier.weight(1f))
            DockTab(item = settings, selected = currentRoute == settings.route, onClick = { onNavigate(settings.route) }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun DockTab(
    item: BottomNavItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .height(64.dp)
            .semantics { this.selected = selected }
            .clickable(onClick = onClick)
    ) {
        val reduced = rememberReducedMotion()
        val emphasis by animateFloatAsState(
            targetValue = if (selected) 1f else 0f,
            animationSpec = tween(if (reduced) 0 else 180, easing = FastOutSlowInEasing),
            label = "Dock selection"
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .width(28.dp)
                .height(2.5.dp)
                .graphicsLayer { scaleX = emphasis; alpha = emphasis }
                .background(BillSafeColors.Vermilion)
        )
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = if (selected) BillSafeColors.Ink else BillSafeColors.InkMuted,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) BillSafeColors.Ink else BillSafeColors.InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

