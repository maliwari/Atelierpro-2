package com.atelierpro.couture.ui

import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.atelierpro.couture.data.OrderEntity
import com.atelierpro.couture.license.LicenseStatus
import com.atelierpro.couture.ui.components.SyncStatusIndicator
import com.atelierpro.couture.ui.screens.*
import com.atelierpro.couture.ui.theme.*
import java.io.File

enum class AtelierTab(val label: String) {
    ACCUEIL("Accueil"),
    COMMANDES("Commandes"),
    CATALOGUE("Catalogue"),
    FINANCES("Finances")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AtelierApp(
    viewModel: AtelierViewModel,
    widthSizeClass: WindowWidthSizeClass
) {
    val state by viewModel.uiState.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsState()
    val licenseEval by viewModel.licenseEvaluation.collectAsState()
    val usedCodes by viewModel.usedCodes.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isTablet = widthSizeClass != WindowWidthSizeClass.Compact

    var showSubscriptionScreen by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var currentTab by remember { mutableStateOf(AtelierTab.ACCUEIL) }
    var catalogSubTab by remember { mutableIntStateOf(0) }
    var selectedOrderId by remember { mutableStateOf<String?>(null) }
    var financeUnlocked by remember { mutableStateOf(false) }
    var showOrderEditor by remember { mutableStateOf(false) }
    var editingOrder by remember { mutableStateOf<OrderEntity?>(null) }
    var orderEditorClientId by remember { mutableStateOf<String?>(null) }
    var orderFilterPreset by remember { mutableStateOf("En cours") }
    var orderFilterVersion by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner, state.settings.pinEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshClockAndLicense()
            }
            if (event == Lifecycle.Event.ON_STOP && state.settings.pinEnabled) {
                financeUnlocked = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!state.loaded || licenseEval == null) {
        Surface(modifier = Modifier.fillMaxSize(), color = CreamCanvas) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = IndigoAtelier)
            }
        }
        return
    }

    val currentLicense = licenseEval!!
    if (currentLicense.isClockTampered) {
        ClockTamperLockScreen(
            license = currentLicense,
            onRecheckClock = { viewModel.refreshClockAndLicense() }
        )
        return
    }

    if (currentLicense.status == LicenseStatus.EXPIRED) {
        SubscriptionScreen(
            license = currentLicense,
            usedCodes = usedCodes,
            isBlocking = true,
            onActivateCode = { viewModel.activateLicenseCode(it) }
        )
        return
    }

    if (showSubscriptionScreen) {
        SubscriptionScreen(
            license = currentLicense,
            usedCodes = usedCodes,
            isBlocking = false,
            onClose = { showSubscriptionScreen = false },
            onActivateCode = { viewModel.activateLicenseCode(it) }
        )
        return
    }

    if (!state.settings.onboardingCompleted) {
        OnboardingScreen(
            onComplete = { name, phone, address, logoPath, currency, pin, pinEnabled, loadSample ->
                viewModel.completeOnboarding(
                    workshopName = name,
                    workshopPhone = phone,
                    workshopAddress = address,
                    workshopLogoPath = logoPath,
                    currency = currency,
                    pin = pin,
                    pinEnabled = pinEnabled,
                    loadSampleData = loadSample
                )
            }
        )
        return
    }

    Scaffold(
        containerColor = CreamCanvas,
        topBar = {
            if (!isTablet) {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.clickable { showProfileDialog = true }
                        ) {
                            if (state.settings.workshopLogoPath.isNotBlank() && File(state.settings.workshopLogoPath).exists()) {
                                AsyncImage(
                                    model = File(state.settings.workshopLogoPath),
                                    contentDescription = state.settings.workshopName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(28.dp).clip(RoundedCornerShape(8.dp))
                                )
                            }
                            Text(
                                state.settings.workshopName,
                                fontWeight = FontWeight.Bold,
                                color = StoneInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        SyncStatusIndicator(
                            syncStatus = syncStatus,
                            pendingCount = pendingSyncCount,
                            onSyncNow = {
                                if (syncStatus.isAuthenticated) {
                                    viewModel.triggerManualSync()
                                    Toast.makeText(context, "Synchronisation lancée…", Toast.LENGTH_SHORT).show()
                                } else {
                                    currentTab = AtelierTab.FINANCES
                                    Toast.makeText(context, "Connectez votre compte Cloud dans Réglages", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.padding(end = 6.dp)
                        )
                        FilledTonalButton(
                            onClick = {
                                editingOrder = null
                                orderEditorClientId = null
                                showOrderEditor = true
                            },
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Nouvelle")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
                )
            }
        },
        bottomBar = {
            if (!isTablet) {
                NavigationBar(containerColor = Color.White) {
                    AtelierTab.entries.forEach { tab ->
                        val icon = when (tab) {
                            AtelierTab.ACCUEIL -> Icons.Default.CalendarToday
                            AtelierTab.COMMANDES -> Icons.Default.ListAlt
                            AtelierTab.CATALOGUE -> Icons.Default.MenuBook
                            AtelierTab.FINANCES -> Icons.Default.AccountBalanceWallet
                        }
                        NavigationBarItem(
                            selected = currentTab == tab,
                            onClick = {
                                if (tab == AtelierTab.CATALOGUE) catalogSubTab = 0
                                currentTab = tab
                            },
                            icon = { Icon(icon, contentDescription = tab.label) },
                            label = { Text(tab.label, maxLines = 1) }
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
            if (isTablet) {
                NavigationRail(
                    containerColor = Color.White,
                    header = {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 12.dp)
                        ) {
                            FloatingActionButton(
                                onClick = {
                                    editingOrder = null
                                    orderEditorClientId = null
                                    showOrderEditor = true
                                },
                                containerColor = IndigoAtelier,
                                contentColor = Color.White
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Nouvelle commande")
                            }
                            SyncStatusIndicator(
                                syncStatus = syncStatus,
                                pendingCount = pendingSyncCount,
                                onSyncNow = {
                                    if (syncStatus.isAuthenticated) {
                                        viewModel.triggerManualSync()
                                        Toast.makeText(context, "Synchronisation lancée…", Toast.LENGTH_SHORT).show()
                                    } else {
                                        currentTab = AtelierTab.FINANCES
                                        Toast.makeText(context, "Connectez votre compte Cloud dans Réglages", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        }
                    }
                ) {
                    AtelierTab.entries.forEach { tab ->
                        val icon = when (tab) {
                            AtelierTab.ACCUEIL -> Icons.Default.CalendarToday
                            AtelierTab.COMMANDES -> Icons.Default.ListAlt
                            AtelierTab.CATALOGUE -> Icons.Default.MenuBook
                            AtelierTab.FINANCES -> Icons.Default.AccountBalanceWallet
                        }
                        NavigationRailItem(
                            selected = currentTab == tab,
                            onClick = {
                                if (tab == AtelierTab.CATALOGUE) catalogSubTab = 0
                                currentTab = tab
                            },
                            icon = { Icon(icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                Crossfade(
                    targetState = currentTab,
                    animationSpec = tween(durationMillis = 160),
                    label = "AtelierTabTransition"
                ) { tab ->
                    when (tab) {
                        AtelierTab.ACCUEIL -> HomeAgendaScreen(
                            state = state,
                            onOpenOrder = { orderId ->
                                selectedOrderId = orderId
                                currentTab = AtelierTab.COMMANDES
                            },
                            onOpenOrdersFiltered = { filter ->
                                orderFilterPreset = filter
                                orderFilterVersion++
                                selectedOrderId = null
                                currentTab = AtelierTab.COMMANDES
                            },
                            onNavigateMercerie = {
                                catalogSubTab = 2
                                currentTab = AtelierTab.CATALOGUE
                            },
                            onNavigateClients = {
                                catalogSubTab = 1
                                currentTab = AtelierTab.CATALOGUE
                            },
                            onOpenProfile = { showProfileDialog = true }
                        )

                        AtelierTab.COMMANDES -> OrdersScreen(
                            state = state,
                            isTablet = isTablet,
                            selectedOrderId = selectedOrderId,
                            initialFilter = orderFilterPreset,
                            filterVersion = orderFilterVersion,
                            onSelectOrder = { selectedOrderId = it },
                            onEditOrder = { order ->
                                editingOrder = order
                                orderEditorClientId = null
                                showOrderEditor = true
                            },
                            onDeleteOrder = { order ->
                                viewModel.deleteOrder(order)
                                Toast.makeText(context, "Commande ${order.reference} supprimée", Toast.LENGTH_SHORT).show()
                            },
                            onUpdateStatus = { order, status ->
                                viewModel.updateOrderStatus(order, status)
                                Toast.makeText(context, "Statut : ${status.label}", Toast.LENGTH_SHORT).show()
                            },
                            onUpdatePayment = { order, amount ->
                                viewModel.updateOrderPayment(order, amount)
                                Toast.makeText(context, "Paiement mis à jour", Toast.LENGTH_SHORT).show()
                            }
                        )

                        AtelierTab.CATALOGUE -> CatalogClientsInventoryScreen(
                            state = state,
                            initialSubTab = catalogSubTab,
                            onCreateOrderForClient = { clientId ->
                                editingOrder = null
                                orderEditorClientId = clientId
                                showOrderEditor = true
                            },
                            onSaveModel = { viewModel.saveModel(it) },
                            onDeleteModel = { viewModel.deleteModel(it) },
                            onSaveClient = { viewModel.saveClient(it) },
                            onDeleteClient = { viewModel.deleteClient(it) },
                            onSaveInventoryItem = { viewModel.saveInventoryItem(it) },
                            onAdjustStock = { item, delta, note, asExpense ->
                                viewModel.adjustInventory(item, delta, note, asExpense)
                            }
                        )

                    AtelierTab.FINANCES -> {
                        if (state.settings.pinEnabled && !financeUnlocked) {
                            PinLockScreen(
                                settings = state.settings,
                                onUnlock = { financeUnlocked = true }
                            )
                        } else {
                            FinancesHrBackupScreen(
                                state = state,
                                licenseEvaluation = currentLicense,
                                onOpenSubscription = { showSubscriptionScreen = true },
                                syncStatus = syncStatus,
                                pendingSyncCount = pendingSyncCount,
                                defaultApiUrl = viewModel.getSyncApiBaseUrl(),
                                connectedEmail = viewModel.getConnectedEmail(),
                                onSyncNow = { viewModel.triggerManualSync() },
                                onAuthenticateCloud = { url, email, pass, regName, regPhone ->
                                    viewModel.authenticateCloud(url, email, pass, regName, regPhone)
                                },
                                onDisconnectCloud = { viewModel.disconnectCloud() },
                                onLock = { financeUnlocked = false },
                                onSaveExpense = { viewModel.saveExpense(it) },
                                onDeleteExpense = { viewModel.deleteExpense(it) },
                                onSaveEmployee = { viewModel.saveEmployee(it) },
                                onDeleteEmployee = { viewModel.deleteEmployee(it) },
                                onUpdateSettings = { name, phone, addr, logo, cur, pinOn, bioOn, newPin ->
                                    viewModel.updateSettings(name, phone, addr, logo, cur, pinOn, bioOn, newPin)
                                },
                                onDatabaseChanged = { viewModel.notifyDatabaseReplaced() },
                                onLoadDemoData = { viewModel.loadDemoData() },
                                onResetClean = { viewModel.resetAllDataClean() }
                            )
                        }
                        }
                    }
                }
            }
        }
    }

    if (showProfileDialog) {
        WorkshopProfileDialog(
            settings = state.settings,
            onDismiss = { showProfileDialog = false },
            onSave = { name, phone, addr, logo, cur ->
                viewModel.updateSettings(
                    workshopName = name,
                    workshopPhone = phone,
                    workshopAddress = addr,
                    workshopLogoPath = logo,
                    currency = cur,
                    pinEnabled = state.settings.pinEnabled,
                    biometricEnabled = state.settings.biometricEnabled,
                    newPin = null
                )
                Toast.makeText(context, "Profil de l’atelier enregistré", Toast.LENGTH_SHORT).show()
            },
            onOpenSecurityAndBackup = {
                currentTab = AtelierTab.FINANCES
            }
        )
    }

    if (showOrderEditor) {
        OrderEditorDialog(
            state = state,
            initialOrder = editingOrder,
            defaultClientId = orderEditorClientId,
            onDismiss = {
                showOrderEditor = false
                editingOrder = null
                orderEditorClientId = null
            },
            onQuickAddClient = { viewModel.saveClient(it) },
            onSaveOrder = { order ->
                viewModel.saveOrder(order)
                selectedOrderId = order.id
                currentTab = AtelierTab.COMMANDES
                showOrderEditor = false
                editingOrder = null
                orderEditorClientId = null
                Toast.makeText(context, "Commande ${order.reference} enregistrée", Toast.LENGTH_SHORT).show()
            }
        )
    }
}
