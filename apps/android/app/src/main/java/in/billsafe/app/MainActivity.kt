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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import `in`.billsafe.app.ui.components.StickerBadge
import `in`.billsafe.app.ui.components.SwissSplashOverlay
import `in`.billsafe.app.ui.components.hardOffsetShadow
import `in`.billsafe.app.ui.navigation.BOTTOM_NAV_ITEMS
import `in`.billsafe.app.ui.navigation.BillSafeRoutes
import `in`.billsafe.app.ui.navigation.BottomNavItem
import `in`.billsafe.app.ui.screens.AddAssetScreen
import `in`.billsafe.app.ui.screens.AssetDetailScreen
import `in`.billsafe.app.ui.screens.BrandGuideDetailScreen
import `in`.billsafe.app.ui.screens.BrandGuideListScreen
import `in`.billsafe.app.ui.screens.CameraScanScreen
import `in`.billsafe.app.ui.screens.ComplaintToolScreen
import `in`.billsafe.app.ui.screens.GstinToolScreen
import `in`.billsafe.app.ui.screens.HomeScreen
import `in`.billsafe.app.ui.screens.LifespanToolScreen
import `in`.billsafe.app.ui.screens.LoginScreen
import `in`.billsafe.app.ui.screens.PrivacyScreen
import `in`.billsafe.app.ui.screens.ProductAnalyzerScreen
import `in`.billsafe.app.ui.screens.SettingsScreen
import `in`.billsafe.app.ui.screens.SomethingBrokeScreen
import `in`.billsafe.app.ui.screens.VaultScreen
import `in`.billsafe.app.ui.theme.BillSafeColors
import `in`.billsafe.app.ui.theme.BillSafeTheme
import kotlinx.coroutines.delay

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
        val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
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
    val pendingPhone by viewModel.pendingPhoneVerification.collectAsState()
    val sharedPayload by viewModel.incomingShare.collectAsState()
    val capturedUri by viewModel.pendingCapturedUri.collectAsState()
    val toastEvent by viewModel.toastEvent.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var showSplash by remember { mutableStateOf(true) }
    val showLoginGate = !showSplash && !cloudConfig.isSignedIn

    val redirectToDashboard: () -> Unit = {
        navController.navigate(BillSafeRoutes.HOME) {
            popUpTo(navController.graph.id) { inclusive = false }
            launchSingleTop = true
        }
    }

    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomChrome = BOTTOM_NAV_ITEMS.any { it.route == currentRoute }

    LaunchedEffect(showSplash) {
        if (showSplash) {
            delay(1850)
            showSplash = false
        }
    }

    LaunchedEffect(sharedPayload) {
        if (sharedPayload != null && currentRoute != BillSafeRoutes.ADD) {
            showSplash = false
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable { showSplash = true }
                                ) {
                                    BillSafeMark(size = 28.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = "BILLSAFE",
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.2.sp
                                        ),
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
                                        text = if (cloudConfig.isSyncing) "Syncing" else "Synced",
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
                                .background(Color.White)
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
                NavHost(
                    navController = navController,
                    startDestination = BillSafeRoutes.HOME,
                    enterTransition = {
                        fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing))
                    },
                    exitTransition = {
                        fadeOut(animationSpec = tween(140, easing = FastOutSlowInEasing))
                    },
                    popEnterTransition = {
                        fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing))
                    },
                    popExitTransition = {
                        fadeOut(animationSpec = tween(140, easing = FastOutSlowInEasing))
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
                            onOpenAsset = { id -> navController.navigate(BillSafeRoutes.assetDetail(id)) },
                            onOpenGstinTool = { navController.navigate(BillSafeRoutes.TOOL_GSTIN) },
                            onOpenLifespanTool = { navController.navigate(BillSafeRoutes.TOOL_LIFESPAN) },
                            onOpenComplaintTool = { navController.navigate(BillSafeRoutes.TOOL_COMPLAINT) },
                            onOpenGuides = { navController.navigate(BillSafeRoutes.GUIDES) }
                        )
                    }

                    composable(BillSafeRoutes.VAULT) {
                        VaultScreen(
                            state = state,
                            onOpenAsset = { id -> navController.navigate(BillSafeRoutes.assetDetail(id)) }
                        )
                    }

                    composable(BillSafeRoutes.ADD) {
                        AddAssetScreen(
                            sharedPayload = sharedPayload,
                            capturedUri = capturedUri,
                            geminiApiKey = cloudConfig.geminiApiKey,
                            onConsumeCapturedUri = { viewModel.consumeCapturedUri() },
                            onOpenCameraScan = { navController.navigate(BillSafeRoutes.CAMERA_SCAN) },
                            onConsumeShare = { viewModel.consumeIncomingShare() },
                            onNotify = viewModel::showMessage,
                            onCheckDuplicate = viewModel::findDuplicate,
                            onSave = { name, brand, category, seller, invNo, gstin, pDate, amountPaise, wMonths, serial, notes, source, uri, rot, presetIds ->
                                val presets = presetIds.mapNotNull { pid -> MaintenancePresets.ALL.firstOrNull { it.id == pid } }
                                viewModel.addAsset(
                                    name, brand, category, seller, invNo, gstin, pDate, amountPaise,
                                    wMonths, serial, notes, source, uri, rot, presets
                                ) { assetId ->
                                    if (state.profile.localPushReminders) onRequestNotificationPermission()
                                    navController.navigate(BillSafeRoutes.assetDetail(assetId)) {
                                        popUpTo(BillSafeRoutes.VAULT)
                                    }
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
                            onCheckDuplicate = viewModel::findDuplicate,
                            onSave = { name, brand, category, seller, invNo, gstin, pDate, amountPaise, wMonths, serial, notes, _, uri, rot, _ ->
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
                                    navController.popBackStack()
                                }
                            }
                        )
                    }

                    composable(BillSafeRoutes.ANALYZER) {
                        ProductAnalyzerScreen(
                            state = state,
                            geminiApiKey = cloudConfig.geminiApiKey,
                            onSaveProduct = viewModel::saveAnalyzedProduct,
                            onDeleteProduct = viewModel::deleteAnalyzedProduct,
                            onToggleTaskToday = viewModel::toggleAnalyzerTaskToday,
                            onSkipTaskToday = viewModel::skipAnalyzerTaskToday,
                            onOpenAiSettings = {
                                navController.navigate(BillSafeRoutes.SETTINGS) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onNotify = viewModel::showMessage
                        )
                    }

                    composable(BillSafeRoutes.SETTINGS) {
                        SettingsScreen(
                            state = state,
                            cloudConfig = cloudConfig,
                            onSaveProfile = viewModel::updateUserProfile,
                            onSaveGeminiKey = viewModel::saveGeminiKey,
                            onSignOut = viewModel::firebaseSignOut,
                            onToggleLocalPushReminders = { enabled ->
                                if (enabled) onRequestNotificationPermission()
                                viewModel.toggleLocalPushReminders(enabled)
                            },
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
                            onOpenSomethingBroke = { navController.navigate(BillSafeRoutes.SOMETHING_BROKE) }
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
                            onDelete = { id -> viewModel.deleteAsset(id) { navController.popBackStack() } },
                            onDeleteAttachment = viewModel::deleteAttachment,
                            onToggleLifecycle = viewModel::toggleLifecycleDone,
                            onOpenAnalyzer = {
                                navController.navigate(BillSafeRoutes.ANALYZER) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onOpenGuide = { slug -> navController.navigate(BillSafeRoutes.guideDetail(slug)) },
                            onOpenAttachment = { path, mime -> viewModel.openFile(path, mime, context) },
                            onShareAttachment = { path, mime -> viewModel.shareExistingFile(path, mime, context) }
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

        // Mandatory Login screen right after the landing animation completes
        AnimatedVisibility(
            visible = showLoginGate,
            enter = fadeIn(tween(260, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(220, easing = FastOutSlowInEasing))
        ) {
            LoginScreen(
                cloudConfig = cloudConfig,
                pendingPhoneNumber = pendingPhone?.second,
                onSignIn = { email, pw ->
                    viewModel.firebaseSignIn(email, pw, onAuthenticated = redirectToDashboard)
                },
                onSignUp = { email, pw ->
                    viewModel.firebaseSignUp(email, pw, onAuthenticated = redirectToDashboard)
                },
                onSignInWithGoogle = {
                    val activity = context as? ComponentActivity
                    if (activity != null) {
                        viewModel.firebaseSignInWithGoogle(activity, onAuthenticated = redirectToDashboard)
                    } else {
                        viewModel.showMessage("Cannot start Google Sign-In from this screen.")
                    }
                },
                onSendPhoneOtp = { phone ->
                    val activity = context as? ComponentActivity
                    if (activity != null) {
                        viewModel.firebaseSendPhoneOtp(activity, phone, onAuthenticated = redirectToDashboard)
                    } else {
                        viewModel.showMessage("Cannot start phone verification from this screen.")
                    }
                },
                onVerifyPhoneOtp = { code ->
                    viewModel.firebaseVerifyPhoneOtp(code, onAuthenticated = redirectToDashboard)
                },
                onClearPhoneOtp = viewModel::clearPendingPhoneOtp,
                onResetPassword = viewModel::firebaseResetPassword
            )
        }

        AnimatedVisibility(
            visible = showSplash,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(240, easing = FastOutSlowInEasing))
        ) {
            SwissSplashOverlay(onSkip = { showSplash = false })
        }

        if (!showSplash && !storageIssue.isNullOrBlank()) {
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
    val analyzer = BOTTOM_NAV_ITEMS.first { it.route == BillSafeRoutes.ANALYZER }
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
                .background(Color.White)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DockTab(item = home, shortLabel = "Home", selected = currentRoute == home.route, onClick = { onNavigate(home.route) }, modifier = Modifier.weight(1f))
            DockTab(item = vault, shortLabel = "Bills", selected = currentRoute == vault.route, onClick = { onNavigate(vault.route) }, modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (addSelected) BillSafeColors.Secondary else BillSafeColors.Primary)
                    .border(1.dp, BillSafeColors.ControlBorder, RoundedCornerShape(10.dp))
                    .clickable { onNavigate(BillSafeRoutes.ADD) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (addSelected) Icons.Rounded.Close else Icons.Rounded.Add,
                    contentDescription = "Add bill",
                    tint = BillSafeColors.Ink,
                    modifier = Modifier.size(22.dp)
                )
            }
            DockTab(item = analyzer, shortLabel = "Analyze", selected = currentRoute == analyzer.route, onClick = { onNavigate(analyzer.route) }, modifier = Modifier.weight(1f))
            DockTab(item = settings, shortLabel = "Settings", selected = currentRoute == settings.route, onClick = { onNavigate(settings.route) }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun DockTab(
    item: BottomNavItem,
    shortLabel: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .height(64.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(26.dp)
                .then(
                    if (selected) Modifier
                        .background(BillSafeColors.Primary, RoundedCornerShape(13.dp))
                        .border(1.dp, BillSafeColors.ControlBorder, RoundedCornerShape(13.dp))
                    else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                contentDescription = item.label,
                tint = if (selected) BillSafeColors.Ink else BillSafeColors.InkMuted,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = shortLabel,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 10.5.sp,
                letterSpacing = 0.sp
            ),
            color = if (selected) BillSafeColors.Ink else BillSafeColors.InkMuted,
            maxLines = 1
        )
    }
}
