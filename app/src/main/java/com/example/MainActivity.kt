package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.signOutGoogle
import com.example.data.model.AccountingVoucher
import com.example.data.model.VoucherType
import com.example.data.preferences.ReminderPreferencesRepository
import com.example.data.repository.AccountingRepository
import com.example.domain.CalendarDate
import com.example.domain.ComplianceDeadlineEngine
import com.example.domain.ContractExpiryAlert
import com.example.domain.ContractExpiryEngine
import com.example.domain.DebtOverdueAlert
import com.example.domain.DebtOverdueEngine
import com.example.domain.ReminderSettings
import com.example.domain.ReportExportEngine
import com.example.domain.ReportExportFormat
import com.example.domain.ReportExportScope
import com.example.domain.WarehouseBacklogReport
import com.example.domain.WarehousePrintService
import com.example.notifications.ComplianceNotificationHelper
import com.example.notifications.DeadlineReminderScheduler
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DeadlineRemindersSheet
import com.example.ui.screens.LedgersScreen
import com.example.ui.screens.PayrollScreen
import com.example.ui.screens.ReportExportSheet
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.TeamAccessSheet
import com.example.ui.screens.VoucherEditorSheet
import com.example.ui.screens.VoucherReadOnlyDialog
import com.example.ui.screens.VouchersScreen
import com.example.ui.theme.KeToan99Theme
import com.example.ui.viewmodel.AccountingDashboardModel
import com.example.ui.viewmodel.AccountingUiState
import com.example.ui.viewmodel.AccountingViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private var openDeadlinesSignal = mutableIntStateOf(0)
    private var openDebtAlertsSignal = mutableIntStateOf(0)
    private var openContractsSignal = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ComplianceNotificationHelper.ensureNotificationChannels(this)
        if (intent?.getBooleanExtra(ComplianceNotificationHelper.EXTRA_OPEN_DEADLINES, false) == true) {
            openDeadlinesSignal.intValue += 1
        }
        if (intent?.getBooleanExtra(ComplianceNotificationHelper.EXTRA_OPEN_DEBT_ALERTS, false) == true) {
            openDebtAlertsSignal.intValue += 1
        }
        if (intent?.getBooleanExtra(ComplianceNotificationHelper.EXTRA_OPEN_CONTRACTS, false) == true) {
            openContractsSignal.intValue += 1
        }
        enableEdgeToEdge()
        setContent {
            KeToan99Theme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppContent(
                        openDeadlinesSignal = openDeadlinesSignal.intValue,
                        openDebtAlertsSignal = openDebtAlertsSignal.intValue,
                        openContractsSignal = openContractsSignal.intValue
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(ComplianceNotificationHelper.EXTRA_OPEN_DEADLINES, false)) {
            openDeadlinesSignal.intValue += 1
        }
        if (intent.getBooleanExtra(ComplianceNotificationHelper.EXTRA_OPEN_DEBT_ALERTS, false)) {
            openDebtAlertsSignal.intValue += 1
        }
        if (intent.getBooleanExtra(ComplianceNotificationHelper.EXTRA_OPEN_CONTRACTS, false)) {
            openContractsSignal.intValue += 1
        }
    }
}

private data class NavDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun AppContent(
    openDeadlinesSignal: Int = 0,
    openDebtAlertsSignal: Int = 0,
    openContractsSignal: Int = 0
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        val email = user.email?.takeIf { it.isNotBlank() }
            ?: user.providerData.firstOrNull { !it.email.isNullOrBlank() }?.email.orEmpty()
        val displayName = user.displayName.orEmpty()
        val defaultCompany = "Công Ty TNHH Dịch Vụ Phát Triển Cơ Khí Bảo Tiến"
        key(uid) {
            AuthenticatedAccountingApp(
                currentUserId = uid,
                currentUserEmail = email,
                currentUserDisplayName = displayName,
                defaultCompanyName = defaultCompany,
                openDeadlinesSignal = openDeadlinesSignal,
                openDebtAlertsSignal = openDebtAlertsSignal,
                openContractsSignal = openContractsSignal
            )
        }
    }
}

@Composable
private fun AuthenticatedAccountingApp(
    currentUserId: String,
    currentUserEmail: String,
    currentUserDisplayName: String,
    defaultCompanyName: String,
    openDeadlinesSignal: Int = 0,
    openDebtAlertsSignal: Int = 0,
    openContractsSignal: Int = 0
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: AccountingViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                AccountingViewModel(
                    repository = AccountingRepository(db),
                    currentUserId = currentUserId,
                    currentUserEmail = currentUserEmail,
                    currentUserDisplayName = currentUserDisplayName,
                    defaultCompanyName = defaultCompanyName,
                    applicationContext = app.applicationContext
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val teamFeedback by viewModel.teamFeedback.collectAsStateWithLifecycle()
    val isMutating by viewModel.isMutating.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var ledgersSubTab by remember { mutableIntStateOf(0) }
    var ledgersOverdueOnly by remember { mutableStateOf(false) }
    var debtOverdueFilterSignal by remember { mutableIntStateOf(0) }
    var ledgersContractsExpiringOnly by remember { mutableStateOf(false) }
    var contractsFilterSignal by remember { mutableIntStateOf(0) }
    var warehouseTabSignal by remember { mutableIntStateOf(0) }
    var reportsSubTab by remember { mutableIntStateOf(0) }
    var reportsTabSignal by remember { mutableIntStateOf(0) }
    var showVoucherSheet by remember { mutableStateOf(false) }
    var editingVoucher by remember { mutableStateOf<AccountingVoucher?>(null) }
    var readOnlyVoucher by remember { mutableStateOf<AccountingVoucher?>(null) }
    var showTeamAccessSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var exportInitialScope by remember { mutableStateOf(ReportExportScope.FULL_PACKAGE) }
    var exportInitialFormat by remember { mutableStateOf(ReportExportFormat.EXCEL) }
    var showDeadlineRemindersSheet by remember { mutableStateOf(false) }
    var remindersInitialTab by remember { mutableIntStateOf(0) }
    var pendingSaveRequest by remember {
        mutableStateOf<Triple<AccountingDashboardModel, ReportExportFormat, ReportExportScope>?>(null)
    }

    val reminderRepo = remember(context) { ReminderPreferencesRepository(context.applicationContext) }
    val reminderSettings by reminderRepo.settingsFlow.collectAsStateWithLifecycle(
        initialValue = ReminderSettings()
    )
    val todayDate = remember { CalendarDate.today() }
    val complianceDeadlines = remember(todayDate, reminderSettings) {
        ComplianceDeadlineEngine.computeDeadlines(todayDate, reminderSettings)
    }
    val urgentDeadlines = remember(complianceDeadlines, reminderSettings.leadDaysBefore) {
        ComplianceDeadlineEngine.selectDueForNotification(complianceDeadlines, reminderSettings.leadDaysBefore)
    }

    LaunchedEffect(reminderSettings.notificationsEnabled, reminderSettings.reminderHour) {
        DeadlineReminderScheduler.syncSchedule(context.applicationContext, reminderSettings)
    }

    LaunchedEffect(openDeadlinesSignal) {
        if (openDeadlinesSignal > 0) {
            remindersInitialTab = 2
            showDeadlineRemindersSheet = true
        }
    }

    LaunchedEffect(openDebtAlertsSignal) {
        if (openDebtAlertsSignal > 0) {
            selectedTab = 3
            ledgersSubTab = 0
            ledgersOverdueOnly = true
            debtOverdueFilterSignal += 1
        }
    }

    LaunchedEffect(openContractsSignal) {
        if (openContractsSignal > 0) {
            selectedTab = 3
            ledgersSubTab = 2
            ledgersContractsExpiringOnly = true
            contractsFilterSignal += 1
        }
    }

    fun writeExportToUri(uri: Uri?) {
        val req = pendingSaveRequest ?: return
        pendingSaveRequest = null
        if (uri == null) return
        val (exportData, format, scopeChoice) = req
        scope.launch {
            runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    ReportExportEngine.generateBytes(exportData, format, scopeChoice)
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                        out.flush()
                    } ?: error("Không thể mở vị trí lưu tệp.")
                }
            }.onSuccess {
                snackbarHostState.showSnackbar("Đã lưu tệp ${format.titleVi} thành công.")
            }.onFailure { err ->
                snackbarHostState.showSnackbar("Lưu tệp thất bại: ${err.localizedMessage ?: "Lỗi ghi tệp"}")
            }
        }
    }

    val saveJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ReportExportFormat.JSON.mimeType),
        onResult = ::writeExportToUri
    )
    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ReportExportFormat.CSV.mimeType),
        onResult = ::writeExportToUri
    )
    val saveExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ReportExportFormat.EXCEL.mimeType),
        onResult = ::writeExportToUri
    )
    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ReportExportFormat.PDF.mimeType),
        onResult = ::writeExportToUri
    )
    val saveXmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ReportExportFormat.XML.mimeType),
        onResult = ::writeExportToUri
    )

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    if (selectedTab != 0) {
        BackHandler { selectedTab = 0 }
    }

    val destinations = remember {
        listOf(
            NavDestination("Tổng quan", Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
            NavDestination("Chứng từ", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong, "nav_vouchers"),
            NavDestination("Lương-BH", Icons.Filled.Badge, Icons.Outlined.Badge, "nav_payroll"),
            NavDestination("Sổ sách", Icons.Filled.AccountBalance, Icons.Outlined.AccountBalance, "nav_ledgers"),
            NavDestination("Báo cáo", Icons.Filled.Assessment, Icons.Outlined.Assessment, "nav_reports")
        )
    }

    fun launchSaveReportFile(
        data: AccountingDashboardModel,
        format: ReportExportFormat,
        exportScope: ReportExportScope
    ) {
        val fileName = ReportExportEngine.suggestedFileName(data, format, exportScope)
        pendingSaveRequest = Triple(data, format, exportScope)
        when (format) {
            ReportExportFormat.JSON -> saveJsonLauncher.launch(fileName)
            ReportExportFormat.CSV -> saveCsvLauncher.launch(fileName)
            ReportExportFormat.EXCEL -> saveExcelLauncher.launch(fileName)
            ReportExportFormat.PDF -> savePdfLauncher.launch(fileName)
            ReportExportFormat.XML -> saveXmlLauncher.launch(fileName)
        }
    }

    fun shareReportFile(
        data: AccountingDashboardModel,
        format: ReportExportFormat,
        exportScope: ReportExportScope
    ) {
        scope.launch {
            runCatching {
                val fileName = ReportExportEngine.suggestedFileName(data, format, exportScope)
                val outFile = withContext(Dispatchers.IO) {
                    val bytes = ReportExportEngine.generateBytes(data, format, exportScope)
                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                    File(dir, fileName).apply { writeBytes(bytes) }
                }
                val contentUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile
                )
                val periodName = data.selectedPeriod.displayLabel(data.profile.fiscalYear)
                val subjectText = if (exportScope == ReportExportScope.FULL_BACKUP) {
                    "Sao lưu dữ liệu kế toán (${data.profile.companyName} - Năm ${data.profile.fiscalYear})"
                } else {
                    "BCTC Thông tư 99 (${data.profile.companyName} - $periodName)"
                }
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = format.mimeType
                    putExtra(Intent.EXTRA_STREAM, contentUri)
                    putExtra(Intent.EXTRA_SUBJECT, subjectText)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(shareIntent, "Chia sẻ tệp ${format.titleVi}")
                )
            }.onFailure { err ->
                snackbarHostState.showSnackbar("Không thể kết xuất tệp: ${err.localizedMessage ?: "Lỗi tạo tệp"}")
            }
        }
    }

    fun sharePdfFile(file: File, subject: String, chooserTitle: String) {
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, chooserTitle))
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar {
                        destinations.forEachIndexed { idx, dest ->
                            NavigationBarItem(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                icon = {
                                    Icon(
                                        imageVector = if (selectedTab == idx) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag(dest.testTag)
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
                if (useNavRail) {
                    NavigationRail {
                        Spacer(modifier = Modifier.height(12.dp))
                        destinations.forEachIndexed { idx, dest ->
                            NavigationRailItem(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                icon = {
                                    Icon(
                                        imageVector = if (selectedTab == idx) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (val state = uiState) {
                        AccountingUiState.Loading -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator()
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Đang đồng bộ sổ kế toán Thông tư 99...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        is AccountingUiState.Error -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "Không thể tải dữ liệu kế toán",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        is AccountingUiState.Success -> {
                            val data = state.data
                            val effectiveDebtAlerts = remember(
                                data.partners,
                                data.vouchers,
                                data.profile.fiscalYear,
                                todayDate,
                                reminderSettings.debtLeadDaysBefore,
                                reminderSettings.remindOverdueReceivable,
                                reminderSettings.remindOverduePayable
                            ) {
                                DebtOverdueEngine.computeDebtAlertOverview(
                                    partners = data.partners,
                                    vouchers = data.vouchers,
                                    fiscalYear = data.profile.fiscalYear,
                                    today = todayDate,
                                    leadDaysBefore = reminderSettings.debtLeadDaysBefore,
                                    includeReceivable = reminderSettings.remindOverdueReceivable,
                                    includePayable = reminderSettings.remindOverduePayable
                                )
                            }

                            // Keep background WorkManager's local open-debt cache synchronized
                            LaunchedEffect(effectiveDebtAlerts.openScheduleSnapshots) {
                                val encoded = DebtOverdueEngine.encodeOpenScheduleJson(
                                    effectiveDebtAlerts.openScheduleSnapshots
                                )
                                reminderRepo.saveCachedDebtScheduleJson(encoded)
                            }

                            val effectiveContractAlerts = remember(
                                data.contracts,
                                todayDate,
                                reminderSettings.contractLeadDaysBefore,
                                reminderSettings.remindContractExpiry
                            ) {
                                ContractExpiryEngine.computeContractAlertOverview(
                                    contracts = data.contracts,
                                    today = todayDate,
                                    defaultLeadDaysBefore = reminderSettings.contractLeadDaysBefore,
                                    includeSalesPurchase = reminderSettings.remindContractExpiry,
                                    includeLabor = reminderSettings.remindContractExpiry
                                )
                            }

                            // Keep background WorkManager's local fixed-term contracts cache synchronized
                            LaunchedEffect(effectiveContractAlerts.activeFixedTermSnapshots) {
                                val encodedContracts = ContractExpiryEngine.encodeActiveScheduleJson(
                                    effectiveContractAlerts.activeFixedTermSnapshots
                                )
                                reminderRepo.saveCachedContractScheduleJson(encodedContracts)
                            }

                            val sendSingleDebtPush: (DebtOverdueAlert) -> Unit = { alert ->
                                val sent = ComplianceNotificationHelper.postDebtOverdueNotification(
                                    context = context.applicationContext,
                                    alert = alert,
                                    isTestPreview = false
                                )
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (sent) {
                                            "Đã gửi thông báo nhắc hạn công nợ cho ${alert.partnerName}."
                                        } else {
                                            "Vui lòng cấp quyền thông báo trong mục Cài đặt nhắc để đẩy cảnh báo."
                                        }
                                    )
                                }
                            }

                            val sendAllOverdueDebtPushes: () -> Unit = {
                                val targets = effectiveDebtAlerts.alerts.take(3)
                                if (targets.isEmpty()) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            "Hiện không có khoản công nợ nào quá hạn hoặc sắp đến hạn."
                                        )
                                    }
                                } else {
                                    var sentCount = 0
                                    targets.forEach { alert ->
                                        if (ComplianceNotificationHelper.postDebtOverdueNotification(
                                                context = context.applicationContext,
                                                alert = alert,
                                                isTestPreview = false
                                            )
                                        ) {
                                            sentCount++
                                        }
                                    }
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (sentCount > 0) {
                                                "Đã đẩy $sentCount cảnh báo công nợ quá hạn/sắp hạn lên thanh trạng thái."
                                            } else {
                                                "Vui lòng cấp quyền thông báo đẩy trên thiết bị trước khi gửi."
                                            }
                                        )
                                    }
                                }
                            }

                            val sendSingleContractPush: (ContractExpiryAlert) -> Unit = { alert ->
                                val sent = ComplianceNotificationHelper.postContractExpiryNotification(
                                    context = context.applicationContext,
                                    alert = alert,
                                    isTestPreview = false
                                )
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (sent) {
                                            "Đã gửi thông báo nhắc hạn hợp đồng ${alert.contractNo}."
                                        } else {
                                            "Vui lòng cấp quyền thông báo trong mục Cài đặt nhắc để đẩy cảnh báo."
                                        }
                                    )
                                }
                            }

                            val sendAllExpiringContractPushes: () -> Unit = {
                                val targets = effectiveContractAlerts.alerts.take(3)
                                if (targets.isEmpty()) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            "Hiện không có hợp đồng nào quá hạn hoặc sắp hết hạn."
                                        )
                                    }
                                } else {
                                    var sentCount = 0
                                    targets.forEach { alert ->
                                        if (ComplianceNotificationHelper.postContractExpiryNotification(
                                                context = context.applicationContext,
                                                alert = alert,
                                                isTestPreview = false
                                            )
                                        ) {
                                            sentCount++
                                        }
                                    }
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (sentCount > 0) {
                                                "Đã đẩy $sentCount cảnh báo hợp đồng sắp hết hạn lên thanh trạng thái."
                                            } else {
                                                "Vui lòng cấp quyền thông báo đẩy trên thiết bị trước khi gửi."
                                            }
                                        )
                                    }
                                }
                            }

                            val openVoucherOrView: (AccountingVoucher) -> Unit = { voucher ->
                                val canEditThis = data.currentPermissions.canWriteVouchers &&
                                    (voucher.resolvedType() != VoucherType.KC || data.currentPermissions.canClosePeriod)
                                if (canEditThis) {
                                    editingVoucher = voucher
                                    showVoucherSheet = true
                                } else {
                                    readOnlyVoucher = voucher
                                }
                            }
                            val openExportDialog: () -> Unit = {
                                if (data.currentPermissions.canExportReports) {
                                    showExportSheet = true
                                } else {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            "Tài khoản của bạn chưa được cấp quyền kết xuất tệp BCTC."
                                        )
                                    }
                                }
                            }

                            when (selectedTab) {
                                0 -> DashboardScreen(
                                    data = data,
                                    onSelectPeriod = viewModel::selectPeriod,
                                    onOpenNewVoucher = {
                                        editingVoucher = null
                                        showVoucherSheet = true
                                    },
                                    onOpenVoucherDetail = openVoucherOrView,
                                    onOpenReports = {
                                        reportsSubTab = 0
                                        reportsTabSignal += 1
                                        selectedTab = 4
                                    },
                                    onOpenIncomeStatement = {
                                        reportsSubTab = 1
                                        reportsTabSignal += 1
                                        selectedTab = 4
                                    },
                                    onOpenCashFlowForecast = {
                                        reportsSubTab = 3
                                        reportsTabSignal += 1
                                        selectedTab = 4
                                    },
                                    onOpenPartnerDebt = {
                                        ledgersSubTab = 0
                                        ledgersOverdueOnly = false
                                        debtOverdueFilterSignal += 1
                                        selectedTab = 3
                                    },
                                    onOpenOverdueDebt = {
                                        ledgersSubTab = 0
                                        ledgersOverdueOnly = true
                                        debtOverdueFilterSignal += 1
                                        selectedTab = 3
                                    },
                                    onOpenProducts = {
                                        ledgersSubTab = 1
                                        selectedTab = 3
                                    },
                                    onOpenContracts = {
                                        ledgersSubTab = 2
                                        ledgersContractsExpiringOnly = false
                                        contractsFilterSignal += 1
                                        selectedTab = 3
                                    },
                                    onOpenExpiringContracts = {
                                        ledgersSubTab = 2
                                        ledgersContractsExpiringOnly = true
                                        contractsFilterSignal += 1
                                        selectedTab = 3
                                    },
                                    onOpenWarehouse = {
                                        ledgersSubTab = 3
                                        warehouseTabSignal += 1
                                        selectedTab = 3
                                    },
                                    onRunClosing = { viewModel.runAutomaticPeriodClosing(data) },
                                    onExportCsv = openExportDialog,
                                    onOpenManualBackup = { preferredFormat ->
                                        if (data.currentPermissions.canExportReports) {
                                            exportInitialScope = ReportExportScope.FULL_BACKUP
                                            exportInitialFormat = preferredFormat
                                            showExportSheet = true
                                        } else {
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    "Tài khoản của bạn chưa được cấp quyền kết xuất và sao lưu dữ liệu."
                                                )
                                            }
                                        }
                                    },
                                    onLoadSampleData = { viewModel.loadSamplePeriodData(data.profile.fiscalYear) },
                                    onSaveCompanyProfile = { name, tax, addr, year, rate ->
                                        viewModel.saveCompanyProfile(name, tax, addr, year, rate)
                                    },
                                    onOpenTeamAccess = { showTeamAccessSheet = true },
                                    debtAlerts = effectiveDebtAlerts,
                                    contractAlerts = effectiveContractAlerts,
                                    urgentDeadlineCount = urgentDeadlines.size +
                                        effectiveDebtAlerts.totalAlertCount +
                                        effectiveContractAlerts.totalAlertCount,
                                    nextUrgentDeadline = urgentDeadlines.firstOrNull()
                                        ?: complianceDeadlines.firstOrNull { !it.isCompleted },
                                    onOpenDeadlineReminders = {
                                        remindersInitialTab = when {
                                            effectiveDebtAlerts.hasAnyAlert -> 0
                                            effectiveContractAlerts.hasAnyAlert -> 1
                                            else -> 2
                                        }
                                        showDeadlineRemindersSheet = true
                                    },
                                    onSignOut = {
                                        signOutGoogle(credentialManager, scope)
                                    }
                                )

                                1 -> VouchersScreen(
                                    data = data,
                                    onCreateVoucher = {
                                        editingVoucher = null
                                        showVoucherSheet = true
                                    },
                                    onEditVoucher = openVoucherOrView,
                                    onDeleteVoucher = viewModel::deleteVoucher
                                )

                                2 -> PayrollScreen(
                                    data = data,
                                    onSelectPayrollMonth = viewModel::selectPayrollMonth,
                                    onSaveEmployee = { emp -> viewModel.saveEmployee(emp) },
                                    onDeleteEmployee = viewModel::deleteEmployee,
                                    onSaveAttendance = { rec -> viewModel.saveAttendance(rec) },
                                    onMarkFullAttendance = { viewModel.markFullAttendanceForMonth(data) },
                                    onMarkDayForAll = { day, code ->
                                        viewModel.markDayForAllEmployees(data, day, code)
                                    },
                                    onExportTimesheet = {
                                        if (data.currentPermissions.canExportReports) {
                                            exportInitialScope = ReportExportScope.TIMESHEET_ONLY
                                            showExportSheet = true
                                        }
                                    },
                                    onLoadSampleEmployees = viewModel::loadSampleEmployees,
                                    onApplyInsuranceModeToAll = { mode ->
                                        viewModel.applyInsuranceModeToAllEmployees(data, mode)
                                    },
                                    onPostPayrollAccrual = { viewModel.postPayrollAccrualVoucher(data) },
                                    onPostSalaryPayment = { payByBank ->
                                        viewModel.postSalaryPaymentVoucher(data, payByBank)
                                    },
                                    onPostInsuranceRemittance = { payByBank ->
                                        viewModel.postInsuranceRemittanceVoucher(data, payByBank)
                                    }
                                )

                                3 -> LedgersScreen(
                                    data = data,
                                    initialTab = ledgersSubTab,
                                    debtAlerts = effectiveDebtAlerts,
                                    contractAlerts = effectiveContractAlerts,
                                    contractLeadDaysBefore = reminderSettings.contractLeadDaysBefore,
                                    initialDebtOverdueOnly = ledgersOverdueOnly,
                                    debtOverdueFilterSignal = debtOverdueFilterSignal,
                                    initialContractsExpiringOnly = ledgersContractsExpiringOnly,
                                    contractsFilterSignal = contractsFilterSignal,
                                    warehouseTabSignal = warehouseTabSignal,
                                    computeGeneralLedger = { code -> viewModel.computeGeneralLedger(code, data) },
                                    onUpdateOpeningBalance = { code, debit, credit ->
                                        viewModel.updateOpeningBalance(code, debit, credit)
                                    },
                                    onAddCustomAccount = { code, name, parent, nature, debit, credit ->
                                        viewModel.addCustomAccount(code, name, parent, nature, debit, credit)
                                    },
                                    onSavePartner = { partner -> viewModel.savePartner(partner) },
                                    onDeletePartner = { partner -> viewModel.deletePartner(partner) },
                                    onRecordDebtSettlement = { partnerName, isAr, amount, payByBank, date, note, onDone ->
                                        viewModel.recordDebtSettlement(
                                            data = data,
                                            partnerName = partnerName,
                                            isReceivable131 = isAr,
                                            amount = amount,
                                            payByBank = payByBank,
                                            voucherDate = date,
                                            note = note,
                                            onDone = onDone
                                        )
                                    },
                                    onSendDebtReminder = sendSingleDebtPush,
                                    onSendAllOverdueDebtReminders = sendAllOverdueDebtPushes,
                                    onOpenDebtReminderSettings = {
                                        remindersInitialTab = 3
                                        showDeadlineRemindersSheet = true
                                    },
                                    onExportPartnerDebt = {
                                        if (data.currentPermissions.canExportReports) {
                                            exportInitialScope = ReportExportScope.PARTNER_DEBT_ONLY
                                            showExportSheet = true
                                        }
                                    },
                                    onSaveProduct = { product -> viewModel.saveProduct(product) },
                                    onDeleteProduct = { product -> viewModel.deleteProduct(product) },
                                    onExportProducts = {
                                        if (data.currentPermissions.canExportReports) {
                                            exportInitialScope = ReportExportScope.PRODUCTS_ONLY
                                            showExportSheet = true
                                        }
                                    },
                                    onSaveContract = { contract -> viewModel.saveContract(contract) },
                                    onDeleteContract = { contract -> viewModel.deleteContract(contract) },
                                    onSendContractReminder = sendSingleContractPush,
                                    onSendAllExpiringContractReminders = sendAllExpiringContractPushes,
                                    onSaveWarehouseOrder = { order -> viewModel.saveWarehouseOrder(order) },
                                    onDeleteWarehouseOrder = { order -> viewModel.deleteWarehouseOrder(order) },
                                    onSaveWarehouseIssue = { slip, printAfterSave ->
                                        viewModel.saveWarehouseIssue(slip) { savedSlip ->
                                            if (printAfterSave) {
                                                WarehousePrintService.printGoodsIssueSlip(
                                                    context = context,
                                                    profile = data.profile,
                                                    slip = savedSlip
                                                ).onFailure { err ->
                                                    scope.launch {
                                                        snackbarHostState.showSnackbar(
                                                            "Không thể mở hộp thoại in: ${err.localizedMessage ?: "Lỗi in ấn"}"
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    onDeleteWarehouseIssue = { slip -> viewModel.deleteWarehouseIssue(slip) },
                                    onPrintWarehouseIssue = { slip ->
                                        WarehousePrintService.printGoodsIssueSlip(
                                            context = context,
                                            profile = data.profile,
                                            slip = slip
                                        ).onFailure { err ->
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    "Không thể in phiếu xuất kho: ${err.localizedMessage ?: "Lỗi in ấn"}"
                                                )
                                            }
                                        }
                                    },
                                    onShareWarehouseIssuePdf = { slip ->
                                        scope.launch {
                                            val result = withContext(Dispatchers.IO) {
                                                WarehousePrintService.exportGoodsIssueSlipPdf(context, data.profile, slip)
                                            }
                                            result.onSuccess { file ->
                                                sharePdfFile(
                                                    file = file,
                                                    subject = "Phiếu xuất kho TT99 - ${slip.slipNo} (${slip.customerName})",
                                                    chooserTitle = "Chia sẻ Phiếu xuất kho TT99 (PDF)"
                                                )
                                            }.onFailure { err ->
                                                snackbarHostState.showSnackbar(
                                                    "Không thể tạo PDF phiếu xuất kho: ${err.localizedMessage ?: "Lỗi"}"
                                                )
                                            }
                                        }
                                    },
                                    onPrintWarehouseBacklogReport = { whReport: WarehouseBacklogReport, filterLabel: String ->
                                        WarehousePrintService.printBacklogReport(
                                            context = context,
                                            profile = data.profile,
                                            report = whReport,
                                            filterCustomerLabel = filterLabel
                                        ).onFailure { err ->
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    "Không thể in báo cáo kho: ${err.localizedMessage ?: "Lỗi in ấn"}"
                                                )
                                            }
                                        }
                                    },
                                    onShareWarehouseBacklogReportPdf = { whReport: WarehouseBacklogReport, filterLabel: String ->
                                        scope.launch {
                                            val result = withContext(Dispatchers.IO) {
                                                WarehousePrintService.exportBacklogReportPdf(context, data.profile, whReport, filterLabel)
                                            }
                                            result.onSuccess { file ->
                                                sharePdfFile(
                                                    file = file,
                                                    subject = "Báo cáo hàng còn lại phải xuất kho ($filterLabel)",
                                                    chooserTitle = "Chia sẻ Báo cáo hàng còn phải xuất (PDF)"
                                                )
                                            }.onFailure { err ->
                                                snackbarHostState.showSnackbar(
                                                    "Không thể tạo PDF báo cáo kho: ${err.localizedMessage ?: "Lỗi"}"
                                                )
                                            }
                                        }
                                    }
                                )

                                else -> ReportsScreen(
                                    data = data,
                                    initialTab = reportsSubTab,
                                    tabSelectionSignal = reportsTabSignal,
                                    onSelectPeriod = viewModel::selectPeriod,
                                    onRunClosing = { viewModel.runAutomaticPeriodClosing(data) },
                                    onExportCsv = openExportDialog,
                                    onOpenPartnerDebt = {
                                        ledgersSubTab = 0
                                        ledgersOverdueOnly = false
                                        debtOverdueFilterSignal += 1
                                        selectedTab = 3
                                    }
                                )
                            }

                            if (showVoucherSheet) {
                                VoucherEditorSheet(
                                    existingVoucher = editingVoucher,
                                    accounts = data.accounts,
                                    partners = data.partners,
                                    fiscalYear = data.profile.fiscalYear,
                                    nextSequenceNumber = data.vouchers.size + 1,
                                    canClosePeriod = data.currentPermissions.canClosePeriod,
                                    onDismiss = {
                                        showVoucherSheet = false
                                        editingVoucher = null
                                    },
                                    onSave = { voucher ->
                                        viewModel.saveVoucher(voucher) {
                                            showVoucherSheet = false
                                            editingVoucher = null
                                        }
                                    }
                                )
                            }

                            if (readOnlyVoucher != null) {
                                VoucherReadOnlyDialog(
                                    voucher = readOnlyVoucher!!,
                                    roleLabel = data.currentRole.labelVi,
                                    onDismiss = { readOnlyVoucher = null }
                                )
                            }

                            if (showExportSheet) {
                                ReportExportSheet(
                                    data = data,
                                    initialScope = exportInitialScope,
                                    initialFormat = exportInitialFormat,
                                    onDismiss = {
                                        showExportSheet = false
                                        exportInitialScope = ReportExportScope.FULL_PACKAGE
                                        exportInitialFormat = ReportExportFormat.EXCEL
                                    },
                                    onSaveToDevice = { format, exportScope ->
                                        showExportSheet = false
                                        exportInitialScope = ReportExportScope.FULL_PACKAGE
                                        exportInitialFormat = ReportExportFormat.EXCEL
                                        launchSaveReportFile(data, format, exportScope)
                                    },
                                    onShareFile = { format, exportScope ->
                                        showExportSheet = false
                                        exportInitialScope = ReportExportScope.FULL_PACKAGE
                                        exportInitialFormat = ReportExportFormat.EXCEL
                                        shareReportFile(data, format, exportScope)
                                    }
                                )
                            }

                            if (showTeamAccessSheet) {
                                TeamAccessSheet(
                                    data = data,
                                    ownUserId = currentUserId,
                                    isMutating = isMutating,
                                    feedback = teamFeedback,
                                    onClearFeedback = viewModel::clearTeamFeedback,
                                    onDismiss = {
                                        viewModel.clearTeamFeedback()
                                        showTeamAccessSheet = false
                                    },
                                    onInviteByGmail = { email, name, role, permissions, onDone ->
                                        viewModel.inviteMemberByGmail(
                                            companyName = data.profile.companyName,
                                            memberEmail = email,
                                            memberDisplayName = name,
                                            role = role,
                                            permissions = permissions,
                                            onDone = onDone
                                        )
                                    },
                                    onUpdatePermissions = viewModel::updateMemberPermissions,
                                    onRevokeMember = viewModel::revokeMember,
                                    onAcceptInvitation = viewModel::acceptInvitation,
                                    onDeclineOrLeave = viewModel::declineOrLeaveWorkspace,
                                    onSwitchWorkspace = viewModel::switchWorkspace,
                                    onSetDefaultWorkspace = viewModel::setDefaultWorkspace
                                )
                            }

                            if (showDeadlineRemindersSheet) {
                                DeadlineRemindersSheet(
                                    settings = reminderSettings,
                                    deadlines = complianceDeadlines,
                                    debtAlerts = effectiveDebtAlerts,
                                    contractAlerts = effectiveContractAlerts,
                                    initialTab = remindersInitialTab,
                                    onDismiss = { showDeadlineRemindersSheet = false },
                                    onUpdateSettings = { transform ->
                                        scope.launch {
                                            val updated = reminderRepo.updateSettings(transform)
                                            DeadlineReminderScheduler.syncSchedule(context.applicationContext, updated)
                                        }
                                    },
                                    onToggleCompleted = { deadlineId ->
                                        scope.launch {
                                            reminderRepo.toggleDeadlineCompleted(deadlineId)
                                        }
                                    },
                                    onOpenPartnerDebtOverdue = {
                                        ledgersSubTab = 0
                                        ledgersOverdueOnly = true
                                        debtOverdueFilterSignal += 1
                                        selectedTab = 3
                                    },
                                    onSendDebtAlertPush = sendSingleDebtPush,
                                    onOpenContractsExpiring = {
                                        ledgersSubTab = 2
                                        ledgersContractsExpiringOnly = effectiveContractAlerts.hasAnyAlert
                                        contractsFilterSignal += 1
                                        selectedTab = 3
                                    },
                                    onSendContractAlertPush = sendSingleContractPush,
                                    onSendTestPush = {
                                        val contractSample = effectiveContractAlerts.alerts.firstOrNull()
                                        val debtSample = effectiveDebtAlerts.alerts.firstOrNull()
                                        val sent = when {
                                            contractSample != null -> ComplianceNotificationHelper.postContractExpiryNotification(
                                                context = context.applicationContext,
                                                alert = contractSample,
                                                isTestPreview = true
                                            )
                                            debtSample != null -> ComplianceNotificationHelper.postDebtOverdueNotification(
                                                context = context.applicationContext,
                                                alert = debtSample,
                                                isTestPreview = true
                                            )
                                            else -> {
                                                val sample = urgentDeadlines.firstOrNull()
                                                    ?: complianceDeadlines.firstOrNull { !it.isCompleted }
                                                    ?: complianceDeadlines.firstOrNull()
                                                if (sample != null) {
                                                    ComplianceNotificationHelper.postDeadlineNotification(
                                                        context = context.applicationContext,
                                                        deadline = sample,
                                                        isTestPreview = true
                                                    )
                                                } else {
                                                    false
                                                }
                                            }
                                        }
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                if (sent) {
                                                    "Đã gửi thông báo đẩy thử nghiệm lên thanh trạng thái."
                                                } else {
                                                    "Vui lòng cấp quyền thông báo để nhận thông báo đẩy."
                                                }
                                            )
                                        }
                                    },
                                    onRunImmediateCheck = {
                                        val dueList = ComplianceDeadlineEngine.selectDueForNotification(
                                            complianceDeadlines,
                                            reminderSettings.leadDaysBefore
                                        )
                                        val debtList = effectiveDebtAlerts.alerts
                                        val contractList = effectiveContractAlerts.alerts
                                        if (dueList.isEmpty() && debtList.isEmpty() && contractList.isEmpty()) {
                                            DeadlineReminderScheduler.triggerImmediateCheck(context.applicationContext)
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    "Không có hợp đồng sắp hết hạn, công nợ quá hạn hay kỳ hạn Thuế/BHXH nào cần nhắc lúc này."
                                                )
                                            }
                                        } else {
                                            var sentCompliance = 0
                                            var sentDebt = 0
                                            var sentContracts = 0
                                            contractList.take(3).forEach { alert ->
                                                if (ComplianceNotificationHelper.postContractExpiryNotification(
                                                        context = context.applicationContext,
                                                        alert = alert,
                                                        isTestPreview = false
                                                    )
                                                ) {
                                                    sentContracts++
                                                }
                                            }
                                            debtList.take(3).forEach { alert ->
                                                if (ComplianceNotificationHelper.postDebtOverdueNotification(
                                                        context = context.applicationContext,
                                                        alert = alert,
                                                        isTestPreview = false
                                                    )
                                                ) {
                                                    sentDebt++
                                                }
                                            }
                                            dueList.take(3).forEach { dl ->
                                                if (ComplianceNotificationHelper.postDeadlineNotification(
                                                        context = context.applicationContext,
                                                        deadline = dl,
                                                        isTestPreview = false
                                                    )
                                                ) {
                                                    sentCompliance++
                                                }
                                            }
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    "Đã đẩy $sentContracts nhắc hợp đồng, $sentDebt cảnh báo công nợ và $sentCompliance nhắc kỳ hạn."
                                                )
                                            }
                                        }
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
