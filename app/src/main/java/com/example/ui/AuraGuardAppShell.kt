package com.example.ui

import android.annotation.SuppressLint
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.hardware.BiometricHelper
import com.example.ui.components.AuraBackdrop
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LoadingCard
import com.example.ui.components.StatusPill
import com.example.ui.screens.AiAdvisorBottomSheet
import com.example.ui.screens.CameraRequestsScreen
import com.example.ui.screens.FamilyScreen
import com.example.ui.screens.FullScreenAlarmOverlay
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.LiveLocationScreen
import com.example.ui.screens.MyDevicesScreen
import com.example.ui.screens.PrivacyPermissionsScreen
import com.example.ui.screens.ProtectedVaultGateScreen
import com.example.ui.screens.RemoteAlarmScreen
import com.example.ui.screens.SecurityAlertsScreen
import com.example.ui.screens.SecurityHistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TwoFactorGateScreen
import com.example.ui.theme.LocalAuraColors
import com.example.viewmodel.AiAdvisorViewModel
import com.example.viewmodel.AuraDashboardData
import com.example.viewmodel.AuraMainViewModel
import com.example.viewmodel.UiState
import kotlinx.coroutines.launch

private data class NavDestinationItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val PrimaryTabs = listOf(
    NavDestinationItem("dashboard", "Dashboard", Icons.Rounded.Dashboard),
    NavDestinationItem("live_location", "Location", Icons.Rounded.LocationOn),
    NavDestinationItem("family", "Family", Icons.Rounded.Groups),
    NavDestinationItem("alerts", "Alerts", Icons.Rounded.WarningAmber),
    NavDestinationItem("devices", "Devices", Icons.Rounded.Devices)
)

private val DrawerExtras = listOf(
    NavDestinationItem("remote_alarm", "Remote Alarm", Icons.Rounded.NotificationsActive),
    NavDestinationItem("camera_requests", "Camera Requests", Icons.Rounded.PhotoCamera),
    NavDestinationItem("security_history", "Security History", Icons.Rounded.History),
    NavDestinationItem("settings", "Settings & Vault", Icons.Rounded.Settings),
    NavDestinationItem("privacy_permissions", "Privacy & Permissions", Icons.Rounded.Security)
)

@SuppressLint("UnusedBoxWithConstraintsScope")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuraGuardAppShell(
    currentUserId: String,
    mainViewModel: AuraMainViewModel,
    aiAdvisorViewModel: AiAdvisorViewModel,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val aura = LocalAuraColors.current

    val dashboardUiState by mainViewModel.dashboardState.collectAsStateWithLifecycle()
    val locationHistoryState by mainViewModel.locationHistoryState.collectAsStateWithLifecycle()
    val selectedLocationDeviceId by mainViewModel.selectedLocationDeviceId.collectAsStateWithLifecycle()
    val isBusy by mainViewModel.isBusy.collectAsStateWithLifecycle()
    val statusMsg by mainViewModel.actionStatusMessage.collectAsStateWithLifecycle()
    val errorMsg by mainViewModel.actionErrorMessage.collectAsStateWithLifecycle()
    val vaultUnlocked by mainViewModel.vaultUnlocked.collectAsStateWithLifecycle()
    val twoFactorVerified by mainViewModel.twoFactorVerified.collectAsStateWithLifecycle()
    val twoFactorCode by mainViewModel.twoFactorChallengeCode.collectAsStateWithLifecycle()
    val decryptedLocalHistory by mainViewModel.decryptedLocalHistory.collectAsStateWithLifecycle()
    val sessionRevoked by mainViewModel.sessionRevoked.collectAsStateWithLifecycle()
    val aiState by aiAdvisorViewModel.uiState.collectAsStateWithLifecycle()

    var showAiAdvisor by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMsg) {
        statusMsg?.let {
            snackbarHostState.showSnackbar(it)
            mainViewModel.clearFeedback()
        }
    }

    LaunchedEffect(sessionRevoked) {
        if (sessionRevoked) {
            onSignOut()
        }
    }

    val data = (dashboardUiState as? UiState.Success)?.data ?: AuraDashboardData()

    // Priority 1: Full-screen Lost-Phone Alarm Overlay when triggered
    val activeAlarm = data.activeIncomingAlarm
    if (activeAlarm != null) {
        FullScreenAlarmOverlay(
            alarm = activeAlarm,
            onStopAlarm = { mainViewModel.stopAlarm(activeAlarm) }
        )
        return
    }

    // Priority 2: Two-Factor Gate if 2FA enabled for this session
    if (data.vaultState.twoFactorEnabled && !twoFactorVerified) {
        TwoFactorGateScreen(
            generatedCodeHint = twoFactorCode,
            errorMessage = errorMsg,
            onVerify = { mainViewModel.verifyTwoFactor(it) },
            onSignOut = onSignOut
        )
        return
    }

    // Priority 3: Protected Security Vault PIN / Biometric Gate when locked
    if (data.vaultState.pinConfigured && !vaultUnlocked) {
        ProtectedVaultGateScreen(
            biometricEnabled = data.vaultState.biometricEnabled,
            intruderTrapArmed = data.vaultState.intruderTrapArmed,
            cameraPermissionGranted = data.permissions.cameraGranted,
            failedAttempts = data.vaultState.failedPinAttempts,
            errorMessage = errorMsg,
            onSubmitPin = { pin -> mainViewModel.submitVaultPin(pin, lifecycleOwner) },
            onBiometricUnlock = {
                BiometricHelper.promptBiometricUnlock(
                    context = context,
                    onSuccess = { mainViewModel.unlockVaultWithBiometric() },
                    onError = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                )
            },
            onRecoverPin = { code, newPin ->
                mainViewModel.recoverPinWithCode(code, newPin) {}
            }
        )
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: "dashboard"
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    val navigateTo: (String) -> Unit = { route ->
        if (route == "live_location" && selectedLocationDeviceId == null) {
            mainViewModel.selectLocationDevice(data.currentDeviceId.ifBlank { null })
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val unreadAlerts = data.securityEvents.count { !it.acknowledged }
    val incomingCamCount = data.pendingIncomingCameraRequests.size

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "AuraGuard",
                            tint = aura.electricBlue,
                            modifier = Modifier.size(30.dp)
                        )
                        Column {
                            Text("AuraGuard", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = data.familyGroup?.name ?: "Personal Command",
                                style = MaterialTheme.typography.labelMedium,
                                color = aura.electricBlue
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

                    (PrimaryTabs + DrawerExtras).forEach { item ->
                        NavigationDrawerItem(
                            selected = currentRoute == item.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navigateTo(item.route)
                            },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label) },
                            badge = {
                                if (item.route == "alerts" && unreadAlerts > 0) {
                                    Badge { Text(unreadAlerts.toString()) }
                                } else if (item.route == "camera_requests" && incomingCamCount > 0) {
                                    Badge { Text(incomingCamCount.toString()) }
                                }
                            }
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

                    NavigationDrawerItem(
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            showAiAdvisor = true
                        },
                        icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = "AI Security Advisor", tint = aura.cyberViolet) },
                        label = { Text("AI Security Advisor") }
                    )

                    if (data.vaultState.pinConfigured) {
                        NavigationDrawerItem(
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                mainViewModel.lockVault()
                            },
                            icon = { Icon(Icons.Rounded.Lock, contentDescription = "Lock Vault", tint = aura.amber) },
                            label = { Text("Lock Security Vault") }
                        )
                    }
                }
            }
        }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.78f)
                        ),
                        navigationIcon = {
                            IconButton(
                                onClick = { scope.launch { drawerState.open() } },
                                modifier = Modifier.testTag("open_drawer_button")
                            ) {
                                Icon(Icons.Rounded.Menu, contentDescription = "Open navigation drawer")
                            }
                        },
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = (PrimaryTabs + DrawerExtras).firstOrNull { it.route == currentRoute }?.label ?: "AuraGuard",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (incomingCamCount > 0) {
                                    StatusPill(
                                        text = "CAM REQ",
                                        color = aura.amber,
                                        pulsing = true
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { showAiAdvisor = true },
                                modifier = Modifier.testTag("topbar_ai_advisor_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = "Open AI Security Advisor",
                                    tint = aura.cyberViolet
                                )
                            }
                            IconButton(
                                onClick = { navigateTo("settings") },
                                modifier = Modifier.testTag("topbar_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = "Open Settings"
                                )
                            }
                        }
                    )
                },
                bottomBar = {
                    if (!useNavigationRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                        ) {
                            PrimaryTabs.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentRoute == tab.route,
                                    onClick = { navigateTo(tab.route) },
                                    icon = {
                                        if (tab.route == "alerts" && unreadAlerts > 0) {
                                            BadgedBox(badge = { Badge { Text(unreadAlerts.toString()) } }) {
                                                Icon(tab.icon, contentDescription = tab.label)
                                            }
                                        } else {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    },
                                    label = {
                                        Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    },
                                    modifier = Modifier.testTag("nav_${tab.route}")
                                )
                            }
                        }
                    }
                },
                floatingActionButton = {
                    FloatingActionButton(
                        onClick = { showAiAdvisor = true },
                        containerColor = aura.cyberViolet,
                        contentColor = Color.White,
                        modifier = Modifier.testTag("fab_ai_advisor")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = "AI Security Advisor")
                    }
                }
            ) { innerPadding ->
                AuraBackdrop(modifier = Modifier.padding(innerPadding)) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        if (useNavigationRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                            ) {
                                Spacer(modifier = Modifier.height(8.dp))
                                PrimaryTabs.forEach { tab ->
                                    NavigationRailItem(
                                        selected = currentRoute == tab.route,
                                        onClick = { navigateTo(tab.route) },
                                        icon = {
                                            if (tab.route == "alerts" && unreadAlerts > 0) {
                                                BadgedBox(badge = { Badge { Text(unreadAlerts.toString()) } }) {
                                                    Icon(tab.icon, contentDescription = tab.label)
                                                }
                                            } else {
                                                Icon(tab.icon, contentDescription = tab.label)
                                            }
                                        },
                                        label = { Text(tab.label) }
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                            errorMsg?.let { err ->
                                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                                    ErrorBanner(message = err, onDismiss = { mainViewModel.clearFeedback() })
                                }
                            }

                            when (val state = dashboardUiState) {
                                is UiState.Loading -> {
                                    Box(
                                        modifier = Modifier.fillMaxSize().padding(24.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        LoadingCard()
                                    }
                                }
                                is UiState.Error -> {
                                    Box(
                                        modifier = Modifier.fillMaxSize().padding(24.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        EmptyStateCard(
                                            icon = Icons.Rounded.WarningAmber,
                                            title = "Connection Issue",
                                            message = state.message
                                        )
                                    }
                                }
                                is UiState.Success -> {
                                    val dash = state.data
                                    NavHost(
                                        navController = navController,
                                        startDestination = "dashboard",
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        composable("dashboard") {
                                            HomeDashboardScreen(
                                                data = dash,
                                                onNavigateRoute = navigateTo,
                                                onQuickAlarm = { target ->
                                                    mainViewModel.triggerRemoteAlarm(
                                                        targetDevice = target,
                                                        message = "Quick Lost-Phone Alert from Dashboard."
                                                    )
                                                },
                                                onOpenAiAdvisor = { showAiAdvisor = true }
                                            )
                                        }
                                        composable("live_location") {
                                            LiveLocationScreen(
                                                data = dash,
                                                selectedDeviceId = selectedLocationDeviceId,
                                                locationHistoryState = locationHistoryState,
                                                onSetSharingMode = { mode, mins ->
                                                    mainViewModel.setLocationSharing(mode, mins)
                                                },
                                                onSelectDevice = { id ->
                                                    mainViewModel.selectLocationDevice(id)
                                                },
                                                onOpenPermissions = { navigateTo("privacy_permissions") }
                                            )
                                        }
                                        composable("family") {
                                            FamilyScreen(
                                                data = dash,
                                                currentUserId = currentUserId,
                                                isBusy = isBusy,
                                                onCreateFamily = { name -> mainViewModel.createFamily(name) },
                                                onJoinFamily = { code -> mainViewModel.joinFamily(code) },
                                                onRegenerateCode = { fam -> mainViewModel.regenerateInviteCode(fam) },
                                                onApproveMember = { fam, mem -> mainViewModel.approveMember(fam, mem) },
                                                onRemoveMember = { fam, mem -> mainViewModel.removeMember(fam, mem) },
                                                onLinkDeviceToFamily = { fam -> mainViewModel.syncMyDeviceToFamily(fam) }
                                            )
                                        }
                                        composable("alerts") {
                                            SecurityAlertsScreen(
                                                data = dash,
                                                onAcknowledgeAlert = { id -> mainViewModel.acknowledgeAlert(id) }
                                            )
                                        }
                                        composable("devices") {
                                            MyDevicesScreen(
                                                data = dash,
                                                currentUserId = currentUserId,
                                                onTriggerAlarm = { dev ->
                                                    mainViewModel.triggerRemoteAlarm(dev, "Remote Lost-Phone Alarm triggered.")
                                                },
                                                onRequestCamera = { dev ->
                                                    mainViewModel.requestRemoteCamera(dev)
                                                    navigateTo("camera_requests")
                                                },
                                                onRevokeDevice = { dev -> mainViewModel.revokeDevice(dev) }
                                            )
                                        }
                                        composable("remote_alarm") {
                                            RemoteAlarmScreen(
                                                data = dash,
                                                isBusy = isBusy,
                                                onTriggerAlarm = { dev, msg ->
                                                    mainViewModel.triggerRemoteAlarm(dev, msg)
                                                },
                                                onStopAlarm = { alarm -> mainViewModel.stopAlarm(alarm) }
                                            )
                                        }
                                        composable("camera_requests") {
                                            CameraRequestsScreen(
                                                data = dash,
                                                isBusy = isBusy,
                                                onRequestCamera = { dev -> mainViewModel.requestRemoteCamera(dev) },
                                                onApproveAndCapture = { req, owner ->
                                                    mainViewModel.approveAndCaptureCameraRequest(req, owner)
                                                },
                                                onRejectOrEnd = { req, reject ->
                                                    mainViewModel.rejectOrEndCameraRequest(req, reject)
                                                }
                                            )
                                        }
                                        composable("security_history") {
                                            SecurityHistoryScreen(
                                                data = dash,
                                                decryptedLocalHistory = decryptedLocalHistory,
                                                onRefreshLocalHistory = { mainViewModel.refreshDecryptedHistory() }
                                            )
                                        }
                                        composable("settings") {
                                            SettingsScreen(
                                                data = dash,
                                                onToggleDarkTheme = { mainViewModel.setDarkTheme(it) },
                                                onConfigurePin = { pin -> mainViewModel.configureVaultPin(pin) },
                                                onToggleBiometric = { enabled ->
                                                    if (enabled) {
                                                        BiometricHelper.promptBiometricUnlock(
                                                            context = context,
                                                            title = "Enable Biometric Unlock",
                                                            subtitle = "Verify your fingerprint or face to enable biometric vault unlock",
                                                            onSuccess = { mainViewModel.toggleBiometric(true) },
                                                            onError = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                                                        )
                                                    } else {
                                                        mainViewModel.toggleBiometric(false)
                                                    }
                                                },
                                                onToggleTwoFactor = { enabled, onCode ->
                                                    mainViewModel.toggleTwoFactor(enabled, onCode)
                                                },
                                                onGenerateRecoveryCode = { onCode ->
                                                    mainViewModel.generateRecoveryBackupCode(onCode)
                                                },
                                                onLockVault = { mainViewModel.lockVault() },
                                                onOpenPrivacyPermissions = { navigateTo("privacy_permissions") },
                                                onSignOut = onSignOut
                                            )
                                        }
                                        composable("privacy_permissions") {
                                            PrivacyPermissionsScreen(
                                                data = dash,
                                                onPermissionsChanged = { mainViewModel.refreshPermissions() },
                                                onUpdateConsents = { hist, cam ->
                                                    mainViewModel.updatePrivacyConsents(hist, cam)
                                                },
                                                onToggleIntruderTrap = { armed ->
                                                    mainViewModel.toggleIntruderTrap(armed)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAiAdvisor) {
        AiAdvisorBottomSheet(
            data = data,
            aiState = aiState,
            onAsk = { query, ctx, deep ->
                aiAdvisorViewModel.askSecurityAdvisor(query, ctx, deep)
            },
            onDismiss = { showAiAdvisor = false }
        )
    }
}
