package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.RoomLedgerRepository
import com.example.ui.screens.AuditLogScreen
import com.example.ui.screens.BorrowersScreen
import com.example.ui.screens.CreateLoanScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.LoanDetailScreen
import com.example.ui.screens.VaultSettingsScreen
import com.example.ui.theme.InkLedgerTheme
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.viewmodel.LedgerMainViewModel
import com.example.ui.viewmodel.LedgerUiState
import com.example.ui.viewmodel.LoanDetailViewModel

const val ROUTE_DASHBOARD = "dashboard"
const val ROUTE_BORROWERS = "borrowers"
const val ROUTE_AUDIT = "audit_log"
const val ROUTE_VAULT = "vault_settings"
const val ROUTE_CREATE_LOAN = "create_loan"
const val ROUTE_LOAN_DETAIL = "loan_detail/{loanId}"

private data class TopLevelTab(
    val route: String,
    val labelResId: Int,
    val icon: ImageVector,
    val testTag: String,
)

private val TOP_LEVEL_TABS = listOf(
    TopLevelTab(ROUTE_DASHBOARD, R.string.nav_ledger, Icons.Rounded.AccountBalanceWallet, "nav_tab_ledger"),
    TopLevelTab(ROUTE_BORROWERS, R.string.nav_borrowers, Icons.Rounded.People, "nav_tab_borrowers"),
    TopLevelTab(ROUTE_AUDIT, R.string.nav_audit, Icons.AutoMirrored.Rounded.ReceiptLong, "nav_tab_audit"),
    TopLevelTab(ROUTE_VAULT, R.string.nav_settings, Icons.Rounded.Tune, "nav_tab_vault"),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        setContent {
            SledgerApp()
        }
    }
}

@Composable
fun SledgerApp() {
    val mainViewModel: LedgerMainViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                LedgerMainViewModel(
                    appContext = app.applicationContext,
                    repository = RoomLedgerRepository(app.applicationContext),
                )
            }
        },
    )

    val isDarkTheme by mainViewModel.isDarkTheme.collectAsStateWithLifecycle()
    val context = LocalContext.current

    DisposableEffect(isDarkTheme) {
        val activity = context as? ComponentActivity
        if (activity != null) {
            val barStyle = if (isDarkTheme) {
                SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            } else {
                SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
            }
            activity.enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
        }
        onDispose {}
    }

    InkLedgerTheme(darkTheme = isDarkTheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            SledgerShell(
                mainViewModel = mainViewModel,
                isDarkTheme = isDarkTheme,
            )
        }
    }
}

@Composable
private fun SledgerShell(
    mainViewModel: LedgerMainViewModel,
    isDarkTheme: Boolean,
) {
    val homeState by mainViewModel.homeState.collectAsStateWithLifecycle()
    val alertPreferences by mainViewModel.alertPreferences.collectAsStateWithLifecycle()
    val isBusy by mainViewModel.isBusy.collectAsStateWithLifecycle()
    val bannerMessage by mainViewModel.bannerMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    LaunchedEffect(bannerMessage) {
        if (!bannerMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(bannerMessage!!)
            mainViewModel.clearBannerMessage()
        }
    }

    val showTopLevelChrome = currentRoute in TOP_LEVEL_TABS.map { it.route }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 600.dp

        val navigateTopLevel: (String) -> Unit = { route ->
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }

        Scaffold(
            contentWindowInsets = WindowInsets.statusBars,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = if (showTopLevelChrome && !isExpanded) 84.dp else 12.dp),
                )
            },
            containerColor = MaterialTheme.colorScheme.background,
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (showTopLevelChrome && isExpanded) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.navigationBarsPadding(),
                        ) {
                            Spacer(modifier = Modifier.height(12.dp))
                            TOP_LEVEL_TABS.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = stringResource(tab.labelResId),
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(tab.labelResId),
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.testTag(tab.testTag),
                                )
                            }
                        }
                        VerticalDivider(
                            modifier = Modifier.fillMaxHeight(),
                            color = LocalLedgerColors.current.hairline,
                        )
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        when (val state = homeState) {
                            is LedgerUiState.Loading -> {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.5.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            is LedgerUiState.Error -> {
                                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = state.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = LocalLedgerColors.current.overdueInk,
                                    )
                                }
                            }
                        is LedgerUiState.Success -> {
                            val homeData = state.data

                            NavHost(
                                navController = navController,
                                startDestination = ROUTE_DASHBOARD,
                                enterTransition = { fadeIn(animationSpec = tween(220)) },
                                exitTransition = { fadeOut(animationSpec = tween(160)) },
                                popEnterTransition = { fadeIn(animationSpec = tween(200)) },
                                popExitTransition = { fadeOut(animationSpec = tween(160)) },
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                composable(ROUTE_DASHBOARD) {
                                    DashboardScreen(
                                        data = homeData,
                                        onOpenLoan = { loanId ->
                                            navController.navigate("loan_detail/$loanId")
                                        },
                                        onCreateLoan = {
                                            navController.navigate(ROUTE_CREATE_LOAN)
                                        },
                                    )
                                }

                                composable(ROUTE_BORROWERS) {
                                    BorrowersScreen(
                                        borrowers = homeData.borrowers,
                                        loans = homeData.loans,
                                        isBusy = isBusy,
                                        onSaveBorrower = { id, name, phone, notes, archived ->
                                            mainViewModel.saveBorrower(id, name, phone, notes, archived)
                                        },
                                        onDeleteBorrower = { borrowerId ->
                                            mainViewModel.deleteBorrower(borrowerId)
                                        },
                                        onOpenLoan = { loanId ->
                                            navController.navigate("loan_detail/$loanId")
                                        },
                                    )
                                }

                                composable(ROUTE_AUDIT) {
                                    AuditLogScreen(
                                        auditLogs = homeData.auditLogs,
                                        onOpenLoan = { loanId ->
                                            navController.navigate("loan_detail/$loanId")
                                        },
                                    )
                                }

                                composable(ROUTE_VAULT) {
                                    VaultSettingsScreen(
                                        adminProfile = homeData.adminProfile,
                                        scheduledAlertCount = homeData.allScheduledAlerts.size,
                                        urgentAlertCount = homeData.urgentSevenDayAlerts.size,
                                        alertPreferences = alertPreferences,
                                        isDarkTheme = isDarkTheme,
                                        isBusy = isBusy,
                                        onUpdateAlertPreferences = { mainViewModel.updateAlertPreferences(it) },
                                        onToggleDarkTheme = { mainViewModel.toggleDarkTheme(it) },
                                        onSendTestAlert = { mainViewModel.sendTestPaymentAlert() },
                                        onExportBackupUri = { uri -> mainViewModel.exportBackupToUri(uri) },
                                        onReadBackupUri = { uri, cb -> mainViewModel.readAndValidateBackupUri(uri, cb) },
                                        onRestoreBackupWithPasscode = { pin, json, cb ->
                                            mainViewModel.restoreBackupWithPasscode(pin, json, cb)
                                        },
                                        onRotatePasscode = { currentPin, newPin, onDone ->
                                            val profile = homeData.adminProfile
                                            if (profile != null) {
                                                mainViewModel.rotateMasterPasscode(profile, currentPin, newPin, onDone)
                                            }
                                        },
                                        onInitializePasscode = { newPin, onDone ->
                                            mainViewModel.initializeMasterPasscode(newPin, onDone)
                                        },
                                    )
                                }

                                composable(
                                    route = ROUTE_CREATE_LOAN,
                                    enterTransition = {
                                        slideInHorizontally(tween(240)) { it / 4 } + fadeIn(tween(220))
                                    },
                                    exitTransition = {
                                        slideOutHorizontally(tween(200)) { it / 4 } + fadeOut(tween(180))
                                    },
                                    popExitTransition = {
                                        slideOutHorizontally(tween(200)) { it / 4 } + fadeOut(tween(180))
                                    },
                                ) {
                                    CreateLoanScreen(
                                        borrowers = homeData.borrowers,
                                        isBusy = isBusy,
                                        onNavigateBack = { navController.popBackStack() },
                                        onSubmitLoan = { existingBorrower, newName, newPhone, newNotes, principal, iType, rateBps, duration, freq, biRule, disbDate, feeType, feeVal, fundSource, customSource, nativeType, nativeRateBps ->
                                            mainViewModel.createLoan(
                                                existingBorrower = existingBorrower,
                                                newBorrowerName = newName,
                                                newBorrowerPhone = newPhone,
                                                newBorrowerNotes = newNotes,
                                                principalCents = principal,
                                                interestType = iType,
                                                interestRateBps = rateBps,
                                                durationMonths = duration,
                                                frequency = freq,
                                                biMonthlyRule = biRule,
                                                disbursementDate = disbDate,
                                                lateFeeType = feeType,
                                                lateFeeValue = feeVal,
                                                fundingSource = fundSource,
                                                fundingSourceCustom = customSource,
                                                nativeInterestType = nativeType,
                                                nativeInterestRateBps = nativeRateBps,
                                            ) { result ->
                                                result.onSuccess { createdLoanId ->
                                                    navController.navigate("loan_detail/$createdLoanId") {
                                                        popUpTo(ROUTE_CREATE_LOAN) { inclusive = true }
                                                    }
                                                }
                                            }
                                        },
                                    )
                                }

                                composable(
                                    route = ROUTE_LOAN_DETAIL,
                                    arguments = listOf(navArgument("loanId") { type = NavType.StringType }),
                                    enterTransition = {
                                        slideInHorizontally(tween(240)) { it / 4 } + fadeIn(tween(220))
                                    },
                                    popExitTransition = {
                                        slideOutHorizontally(tween(200)) { it / 4 } + fadeOut(tween(180))
                                    },
                                ) { backStackEntry ->
                                    val loanId = backStackEntry.arguments?.getString("loanId") ?: ""
                                    val detailViewModel: LoanDetailViewModel = viewModel(
                                        key = "loan_$loanId",
                                        factory = viewModelFactory {
                                            initializer {
                                                val app = checkNotNull(this[APPLICATION_KEY]) {
                                                    "APPLICATION_KEY missing from CreationExtras"
                                                }
                                                LoanDetailViewModel(
                                                    appContext = app.applicationContext,
                                                    repository = RoomLedgerRepository(app.applicationContext),
                                                    loanId = loanId,
                                                )
                                            }
                                        },
                                    )
                                    LoanDetailScreen(
                                        viewModel = detailViewModel,
                                        onNavigateBack = { navController.popBackStack() },
                                        onLoanDeleted = {
                                            mainViewModel.showLoanDeletedBanner()
                                            navController.popBackStack()
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                }

                // Floating Spring-Animated FAB positioned cleanly above the floating dock
                AnimatedVisibility(
                    visible = currentRoute == ROUTE_DASHBOARD,
                    enter = scaleIn(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                    ) + fadeIn(tween(180)),
                    exit = scaleOut(tween(140)) + fadeOut(tween(140)),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(
                            end = 20.dp,
                            bottom = if (showTopLevelChrome && !isExpanded) 86.dp else 20.dp,
                        ),
                ) {
                    FloatingActionButton(
                        onClick = { navController.navigate(ROUTE_CREATE_LOAN) },
                        shape = RoundedCornerShape(18.dp),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        elevation = FloatingActionButtonDefaults.elevation(
                            defaultElevation = 6.dp,
                            pressedElevation = 10.dp,
                        ),
                        modifier = Modifier.testTag("fab_issue_loan"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.action_new_loan),
                        )
                    }
                }

                // Floating Rounded Bottom Navigation Dock (Compact screens)
                if (showTopLevelChrome && !isExpanded) {
                    FloatingNavigationDock(
                        tabs = TOP_LEVEL_TABS,
                        currentRoute = currentRoute,
                        onSelectTab = navigateTopLevel,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingNavigationDock(
    tabs: List<TopLevelTab>,
    currentRoute: String?,
    onSelectTab: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ledgerColors = LocalLedgerColors.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 460.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, ledgerColors.hairline),
        shadowElevation = 10.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                val selected = currentRoute == tab.route
                val pillColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f) else Color.Transparent,
                    animationSpec = tween(200),
                    label = "dockPill_${tab.route}",
                )
                val iconColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(200),
                    label = "dockIcon_${tab.route}",
                )
                val textColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(200),
                    label = "dockText_${tab.route}",
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (selected) 1.08f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                    label = "dockScale_${tab.route}",
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(pillColor)
                        .clickable { onSelectTab(tab.route) }
                        .testTag(tab.testTag),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = stringResource(tab.labelResId),
                            tint = iconColor,
                            modifier = Modifier
                                .size(21.dp)
                                .scale(iconScale),
                        )
                        Text(
                            text = stringResource(tab.labelResId),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
