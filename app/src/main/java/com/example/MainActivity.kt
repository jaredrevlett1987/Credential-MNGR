package com.example

import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.components.PinLockOverlay
import com.example.ui.navigation.CameraCaptureRoute
import com.example.ui.navigation.CredentialDetailRoute
import com.example.ui.navigation.CredentialEditorRoute
import com.example.ui.navigation.ScannerRoute
import com.example.ui.navigation.SecurityRoute
import com.example.ui.navigation.VaultRoute
import com.example.ui.screens.CameraCaptureScreen
import com.example.ui.screens.CredentialDetailScreen
import com.example.ui.screens.CredentialEditorScreen
import com.example.ui.screens.CredentialListScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SecurityScreen
import com.example.ui.state.VaultViewModel
import com.example.ui.theme.VaultScanTheme

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val viewModel: VaultViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val scannerState by viewModel.scannerState.collectAsStateWithLifecycle()

            val darkMode = uiState.securitySettings.darkModeEnabled
            val screenShield = uiState.securitySettings.screenShieldEnabled

            LaunchedEffect(darkMode) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkMode) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkMode) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
            }

            LaunchedEffect(screenShield) {
                if (screenShield) {
                    window.setFlags(
                        WindowManager.LayoutParams.FLAG_SECURE,
                        WindowManager.LayoutParams.FLAG_SECURE
                    )
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            val biometricAvailable = remember {
                val manager = BiometricManager.from(this@MainActivity)
                manager.canAuthenticate(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK
                ) == BiometricManager.BIOMETRIC_SUCCESS
            }

            val launchBiometricPrompt = remember {
                {
                    val executor = ContextCompat.getMainExecutor(this@MainActivity)
                    val prompt = BiometricPrompt(
                        this@MainActivity,
                        executor,
                        object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(
                                result: BiometricPrompt.AuthenticationResult
                            ) {
                                viewModel.unlockWithBiometricSuccess()
                            }
                        }
                    )
                    val promptInfo = BiometricPrompt.PromptInfo.Builder()
                        .setTitle("Unlock VaultScan")
                        .setSubtitle("Authenticate to decrypt your local credentials")
                        .setNegativeButtonText("Use Master PIN")
                        .build()
                    prompt.authenticate(promptInfo)
                }
            }

            VaultScanTheme(darkTheme = darkMode) {
                VaultScanApp(
                    viewModel = viewModel,
                    uiState = uiState,
                    scannerState = scannerState,
                    biometricHardwareAvailable = biometricAvailable,
                    onRequestBiometricUnlock = launchBiometricPrompt
                )
            }
        }
    }
}

private data class TopLevelNavItem(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
private fun VaultScanApp(
    viewModel: VaultViewModel,
    uiState: com.example.ui.state.VaultUiState,
    scannerState: com.example.ui.state.ScannerUiState,
    biometricHardwareAvailable: Boolean,
    onRequestBiometricUnlock: () -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    var showPinSetupOverlay by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeSnackbar()
        }
    }

    val navItems = remember {
        listOf(
            TopLevelNavItem(
                route = VaultRoute,
                labelRes = R.string.nav_vault,
                selectedIcon = Icons.Filled.Lock,
                unselectedIcon = Icons.Outlined.Lock,
                testTag = "nav_tab_vault"
            ),
            TopLevelNavItem(
                route = ScannerRoute,
                labelRes = R.string.nav_scan,
                selectedIcon = Icons.Filled.DocumentScanner,
                unselectedIcon = Icons.Outlined.DocumentScanner,
                testTag = "nav_tab_scanner"
            ),
            TopLevelNavItem(
                route = SecurityRoute,
                labelRes = R.string.nav_audit,
                selectedIcon = Icons.Filled.Security,
                unselectedIcon = Icons.Outlined.Security,
                testTag = "nav_tab_security"
            )
        )
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isTopLevel = currentDestination?.let { dest ->
        dest.hasRoute(VaultRoute::class) ||
            dest.hasRoute(ScannerRoute::class) ||
            dest.hasRoute(SecurityRoute::class)
    } ?: true

    fun navigateTopLevel(target: Any) {
        navController.navigate(target) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 700.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (isTopLevel && !useNavRail) {
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            navItems.forEach { item ->
                                val selected = currentDestination?.hasRoute(item.route::class) == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = stringResource(item.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(item.labelRes)) },
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isTopLevel && useNavRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxHeight()
                                .statusBarsPadding()
                        ) {
                            navItems.forEach { item ->
                                val selected = currentDestination?.hasRoute(item.route::class) == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = stringResource(item.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(item.labelRes)) },
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = VaultRoute,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        composable<VaultRoute> {
                            CredentialListScreen(
                                uiState = uiState,
                                onSearchQueryChange = viewModel::onSearchQueryChanged,
                                onServiceNameSelected = viewModel::onServiceNameSelected,
                                onSortOrderChanged = viewModel::onSortOrderChanged,
                                onCategorySelected = viewModel::onCategorySelected,
                                onToggleFavoritesOnly = viewModel::onToggleFavoritesOnly,
                                onClearFilters = viewModel::clearFilters,
                                onCredentialClick = { id ->
                                    navController.navigate(CredentialDetailRoute(id))
                                },
                                onCopyUsername = { rec ->
                                    viewModel.copyToClipboard("Username", rec.username, isSensitive = false)
                                },
                                onCopyPassword = { rec ->
                                    viewModel.copyToClipboard("Password", rec.password, isSensitive = true)
                                },
                                onToggleFavorite = viewModel::toggleFavorite,
                                onAddManualClick = {
                                    navController.navigate(CredentialEditorRoute(0L))
                                },
                                onGoToScanner = { navigateTopLevel(ScannerRoute) },
                                onLockVaultClick = viewModel::lockVaultNow
                            )
                        }

                        composable<ScannerRoute> {
                            ScannerScreen(
                                scannerState = scannerState,
                                recentSessions = uiState.recentSessions,
                                onScanGooglePhotos = viewModel::scanGooglePhotos,
                                onScanDocuments = viewModel::scanDocuments,
                                onOpenCameraCapture = {
                                    navController.navigate(CameraCaptureRoute)
                                },
                                onScanPastedText = viewModel::scanPastedText,
                                onToggleCandidate = viewModel::toggleCandidateSelection,
                                onUpdateCandidate = viewModel::updateCandidate,
                                onCommitCandidates = {
                                    viewModel.commitSelectedCandidates {
                                        navigateTopLevel(VaultRoute)
                                    }
                                },
                                onDismissReview = viewModel::dismissScanReview,
                                onAddManualFallback = {
                                    navController.navigate(CredentialEditorRoute(0L))
                                }
                            )
                        }

                        composable<CameraCaptureRoute> {
                            CameraCaptureScreen(
                                ocrService = viewModel.cameraOcrService,
                                onBack = { navController.popBackStack() },
                                onConfirmForOcr = { uri, file ->
                                    viewModel.scanCameraCapture(uri, file)
                                    navController.popBackStack()
                                }
                            )
                        }

                        composable<SecurityRoute> {
                            SecurityScreen(
                                uiState = uiState,
                                biometricHardwareAvailable = biometricHardwareAvailable,
                                onRequestSetupPin = { showPinSetupOverlay = true },
                                onDisablePin = viewModel::disableMasterPin,
                                onLockVaultNow = viewModel::lockVaultNow,
                                onBiometricToggle = viewModel::setBiometricEnabled,
                                onScreenShieldToggle = viewModel::setScreenShieldEnabled,
                                onAutoClearClipboardToggle = viewModel::setAutoClearClipboard,
                                onDarkModeToggle = viewModel::setDarkModeEnabled,
                                onWipeVault = viewModel::wipeLocalDatabase,
                                onOpenCredential = { id ->
                                    navController.navigate(CredentialDetailRoute(id))
                                }
                            )
                        }

                        composable<CredentialDetailRoute> { entry ->
                            val route = entry.toRoute<CredentialDetailRoute>()
                            val record by viewModel.observeCredential(route.credentialId)
                                .collectAsStateWithLifecycle(initialValue = null)
                            CredentialDetailScreen(
                                record = record,
                                onBack = { navController.popBackStack() },
                                onEdit = { id ->
                                    navController.navigate(CredentialEditorRoute(id))
                                },
                                onDelete = { id ->
                                    viewModel.deleteCredential(id) {
                                        navController.popBackStack()
                                    }
                                },
                                onToggleFavorite = viewModel::toggleFavorite,
                                onCopyUsername = { rec ->
                                    viewModel.copyToClipboard("Username", rec.username, isSensitive = false)
                                },
                                onCopyPassword = { rec ->
                                    viewModel.copyToClipboard("Password", rec.password, isSensitive = true)
                                }
                            )
                        }

                        composable<CredentialEditorRoute> { entry ->
                            val route = entry.toRoute<CredentialEditorRoute>()
                            CredentialEditorScreen(
                                credentialId = route.credentialId,
                                loadCredential = viewModel::loadCredentialForEdit,
                                onGeneratePassword = viewModel::generateStrongPassword,
                                onSave = { rec ->
                                    viewModel.saveManualOrEditedCredential(rec) {
                                        navController.popBackStack()
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }

        if (uiState.isVaultLocked) {
            PinLockOverlay(
                isSetupMode = false,
                errorMessage = uiState.lockErrorMessage,
                biometricAvailable = biometricHardwareAvailable && uiState.securitySettings.biometricEnabled,
                onPinComplete = { pin -> viewModel.unlockWithPin(pin) },
                onBiometricClick = onRequestBiometricUnlock
            )
        } else if (showPinSetupOverlay) {
            PinLockOverlay(
                isSetupMode = true,
                errorMessage = null,
                biometricAvailable = false,
                onPinComplete = { pin ->
                    viewModel.setupMasterPin(pin)
                    showPinSetupOverlay = false
                },
                onBiometricClick = {},
                onCancelSetup = { showPinSetupOverlay = false }
            )
        }
    }
}
