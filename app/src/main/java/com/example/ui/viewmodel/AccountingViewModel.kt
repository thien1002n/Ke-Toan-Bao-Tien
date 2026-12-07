package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.toVietnameseErrorMessage
import com.example.data.model.AccountNature
import com.example.data.model.AccountingVoucher
import com.example.data.model.AttendanceRecord
import com.example.data.model.BusinessPartner
import com.example.data.model.CompanyProfile
import com.example.data.model.ContractRecord
import com.example.data.model.DailyAttendanceCode
import com.example.data.model.EmployeeRecord
import com.example.data.model.FinancialReportBundle
import com.example.data.model.GeneralLedgerReport
import com.example.data.model.InsuranceContributionMode
import com.example.data.model.LedgerAccount
import com.example.data.model.LinkStatus
import com.example.data.model.MonthlyPayrollSummary
import com.example.data.model.PartnerDebtSummary
import com.example.data.model.ProductItem
import com.example.data.model.ReportPeriod
import com.example.data.model.VoucherStatus
import com.example.data.model.VoucherType
import com.example.data.model.WarehouseIssueSlip
import com.example.data.model.WarehouseOrder
import com.example.data.model.WorkspaceLink
import com.example.data.model.WorkspaceMember
import com.example.data.model.WorkspacePermissions
import com.example.data.model.WorkspaceRole
import com.example.data.repository.AccountingRepository
import com.example.data.workspace.WorkspacePreferencesStore
import com.example.domain.AccountingEngine
import com.example.domain.AutoPostingEngine
import com.example.domain.CashFlowForecastEngine
import com.example.domain.CashFlowForecastReport
import com.example.domain.ContractAlertOverview
import com.example.domain.ContractExpiryEngine
import com.example.domain.DebtAlertOverview
import com.example.domain.DebtOverdueEngine
import com.example.domain.PayrollEngine
import com.example.domain.WarehouseBacklogReport
import com.example.domain.WarehouseEngine
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.Calendar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AccountingUiState {
    data object Loading : AccountingUiState
    data class Success(val data: AccountingDashboardModel) : AccountingUiState
    data class Error(val message: String) : AccountingUiState
}

data class TeamActionFeedback(
    val isError: Boolean,
    val message: String
)

data class AccountingDashboardModel(
    val activeWorkspaceOwnerId: String,
    val defaultWorkspaceOwnerId: String = activeWorkspaceOwnerId,
    val isOwnWorkspace: Boolean,
    val currentRole: WorkspaceRole,
    val currentPermissions: WorkspacePermissions,
    val currentUserEmail: String,
    val profile: CompanyProfile,
    val accounts: List<LedgerAccount>,
    val partners: List<BusinessPartner>,
    val partnerDebts: List<PartnerDebtSummary>,
    val vouchers: List<AccountingVoucher>,
    val selectedPeriod: ReportPeriod,
    val reports: FinancialReportBundle,
    val ownedLinks: List<WorkspaceLink>,
    val incomingLinks: List<WorkspaceLink>,
    val pendingInviteCount: Int,
    val employees: List<EmployeeRecord> = emptyList(),
    val attendanceRecords: List<AttendanceRecord> = emptyList(),
    val products: List<ProductItem> = emptyList(),
    val contracts: List<ContractRecord> = emptyList(),
    val warehouseOrders: List<WarehouseOrder> = emptyList(),
    val warehouseIssues: List<WarehouseIssueSlip> = emptyList(),
    val warehouseReport: WarehouseBacklogReport = WarehouseBacklogReport.EMPTY,
    val selectedPayrollMonth: Int = 1,
    val monthlyPayroll: MonthlyPayrollSummary = PayrollEngine.computeMonthlyPayroll(
        emptyList(),
        emptyList(),
        profile.fiscalYear,
        1
    ),
    val debtAlerts: DebtAlertOverview = DebtAlertOverview.EMPTY,
    val contractAlerts: ContractAlertOverview = ContractAlertOverview.EMPTY,
    val cashFlowForecast: CashFlowForecastReport = CashFlowForecastReport.EMPTY
) {
    val isActiveWorkspaceDefault: Boolean
        get() = activeWorkspaceOwnerId == defaultWorkspaceOwnerId
}

private data class WorkspaceUiSelection(
    val period: ReportPeriod,
    val payrollMonth: Int,
    val defaultWorkspaceOwnerId: String
)

private data class WorkspaceCoreSnapshot(
    val workspaceOwnerId: String,
    val profile: CompanyProfile,
    val accounts: List<LedgerAccount>,
    val partners: List<BusinessPartner>,
    val vouchers: List<AccountingVoucher>,
    val role: WorkspaceRole,
    val permissions: WorkspacePermissions
)

private data class WorkspaceCatalogSnapshot(
    val employees: List<EmployeeRecord>,
    val attendanceRecords: List<AttendanceRecord>,
    val products: List<ProductItem>,
    val contracts: List<ContractRecord>
)

private data class WorkspaceSnapshot(
    val workspaceOwnerId: String,
    val profile: CompanyProfile,
    val accounts: List<LedgerAccount>,
    val partners: List<BusinessPartner>,
    val vouchers: List<AccountingVoucher>,
    val employees: List<EmployeeRecord>,
    val attendanceRecords: List<AttendanceRecord>,
    val products: List<ProductItem>,
    val contracts: List<ContractRecord>,
    val warehouseOrders: List<WarehouseOrder>,
    val warehouseIssues: List<WarehouseIssueSlip>,
    val role: WorkspaceRole,
    val permissions: WorkspacePermissions
)

@OptIn(ExperimentalCoroutinesApi::class)
class AccountingViewModel(
    private val repository: AccountingRepository,
    private val currentUserId: String,
    private val currentUserEmail: String,
    private val currentUserDisplayName: String,
    defaultCompanyName: String,
    private val applicationContext: Context? = null
) : ViewModel() {

    private val _activeWorkspaceOwnerId = MutableStateFlow(currentUserId)
    val activeWorkspaceOwnerId: StateFlow<String> = _activeWorkspaceOwnerId.asStateFlow()

    private val _defaultWorkspaceOwnerId = MutableStateFlow(currentUserId)
    val defaultWorkspaceOwnerId: StateFlow<String> = _defaultWorkspaceOwnerId.asStateFlow()

    private val _selectedPeriod = MutableStateFlow(ReportPeriod.FULL_YEAR)
    val selectedPeriod: StateFlow<ReportPeriod> = _selectedPeriod.asStateFlow()

    private val _selectedPayrollMonth = MutableStateFlow(
        (Calendar.getInstance().get(Calendar.MONTH) + 1).coerceIn(1, 12)
    )
    val selectedPayrollMonth: StateFlow<Int> = _selectedPayrollMonth.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _teamFeedback = MutableStateFlow<TeamActionFeedback?>(null)
    val teamFeedback: StateFlow<TeamActionFeedback?> = _teamFeedback.asStateFlow()

    private val _isMutating = MutableStateFlow(false)
    val isMutating: StateFlow<Boolean> = _isMutating.asStateFlow()

    init {
        viewModelScope.launch {
            val savedDefault = applicationContext?.let { ctx ->
                runCatching {
                    WorkspacePreferencesStore.readDefaultWorkspaceOwnerId(ctx, currentUserId)
                }.getOrDefault(currentUserId)
            } ?: currentUserId
            _defaultWorkspaceOwnerId.value = savedDefault
            if (savedDefault != currentUserId && _activeWorkspaceOwnerId.value == currentUserId) {
                _activeWorkspaceOwnerId.value = savedDefault
            }
        }
        viewModelScope.launch {
            val initResult = repository.ensureInitialized(currentUserId, defaultCompanyName)
            initResult.onFailure { err ->
                Log.w(TAG, "Initialization warning", err)
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Không thể khởi tạo dữ liệu ban đầu.")
            }
        }
    }

    private fun clearRevokedDefaultWorkspace(revokedOwnerId: String) {
        if (_defaultWorkspaceOwnerId.value == revokedOwnerId) {
            _defaultWorkspaceOwnerId.value = currentUserId
        }
        val appCtx = applicationContext ?: return
        viewModelScope.launch {
            runCatching {
                WorkspacePreferencesStore.clearDefaultWorkspaceIfMatching(appCtx, currentUserId, revokedOwnerId)
            }
        }
    }

    private fun observeWorkspaceSnapshot(workspaceOwnerId: String): Flow<WorkspaceSnapshot> {
        val isOwn = workspaceOwnerId == currentUserId
        val membershipFlow: Flow<WorkspaceMember?> = if (isOwn) {
            flowOf(null)
        } else {
            repository.observeMyMembership(workspaceOwnerId, currentUserId)
        }

        val coreFlow = combine(
            repository.observeCompanyProfile(workspaceOwnerId),
            repository.observeAccounts(workspaceOwnerId),
            repository.observePartners(workspaceOwnerId),
            repository.observeVouchers(workspaceOwnerId),
            membershipFlow
        ) { profile, accounts, partners, vouchers, membership ->
            if (!isOwn && (membership == null || !membership.isActive())) {
                clearRevokedDefaultWorkspace(workspaceOwnerId)
                _snackbarMessage.value =
                    "Quyền truy cập sổ kế toán liên kết đã bị thu hồi. Hệ thống đã chuyển về sổ của bạn."
                _activeWorkspaceOwnerId.value = currentUserId
            }
            val effectiveRole = if (isOwn) {
                WorkspaceRole.OWNER
            } else {
                membership?.takeIf { it.isActive() }?.resolvedRole() ?: WorkspaceRole.VIEWER
            }
            val effectivePermissions = if (isOwn) {
                WorkspacePermissions.OWNER_DEFAULTS
            } else {
                membership?.takeIf { it.isActive() }?.resolvedPermissions() ?: WorkspacePermissions.VIEWER_DEFAULTS
            }
            val effectiveProfile = profile ?: CompanyProfile(userId = workspaceOwnerId)
            WorkspaceCoreSnapshot(
                workspaceOwnerId = workspaceOwnerId,
                profile = effectiveProfile,
                accounts = accounts,
                partners = partners,
                vouchers = vouchers,
                role = effectiveRole,
                permissions = effectivePermissions
            )
        }

        val catalogFlow = combine(
            repository.observeEmployees(workspaceOwnerId),
            repository.observeAttendance(workspaceOwnerId),
            repository.observeProducts(workspaceOwnerId),
            repository.observeContracts(workspaceOwnerId)
        ) { employees, attendanceRecords, products, contracts ->
            WorkspaceCatalogSnapshot(
                employees = employees,
                attendanceRecords = attendanceRecords,
                products = products,
                contracts = contracts
            )
        }

        return combine(
            coreFlow,
            catalogFlow,
            repository.observeWarehouseOrders(workspaceOwnerId),
            repository.observeWarehouseIssues(workspaceOwnerId)
        ) { core, catalog, warehouseOrders, warehouseIssues ->
            WorkspaceSnapshot(
                workspaceOwnerId = core.workspaceOwnerId,
                profile = core.profile,
                accounts = core.accounts,
                partners = core.partners,
                vouchers = core.vouchers,
                employees = catalog.employees,
                attendanceRecords = catalog.attendanceRecords,
                products = catalog.products,
                contracts = catalog.contracts,
                warehouseOrders = warehouseOrders,
                warehouseIssues = warehouseIssues,
                role = core.role,
                permissions = core.permissions
            )
        }.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error

            if (!isOwn && firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                Log.w(TAG, "Shared workspace access revoked or denied; reverting to own workspace.")
                clearRevokedDefaultWorkspace(workspaceOwnerId)
                _snackbarMessage.value =
                    "Không còn quyền truy cập sổ liên kết. Hệ thống đã chuyển về sổ của bạn."
                _activeWorkspaceOwnerId.value = currentUserId
            } else {
                throw error
            }
        }
    }

    private val uiSelectionFlow: Flow<WorkspaceUiSelection> = combine(
        _selectedPeriod,
        _selectedPayrollMonth,
        _defaultWorkspaceOwnerId
    ) { period, payrollMonth, defaultOwnerId ->
        WorkspaceUiSelection(
            period = period,
            payrollMonth = payrollMonth,
            defaultWorkspaceOwnerId = defaultOwnerId
        )
    }

    val uiState: StateFlow<AccountingUiState> = combine(
        _activeWorkspaceOwnerId.flatMapLatest { workspaceId -> observeWorkspaceSnapshot(workspaceId) },
        repository.observeOwnedWorkspaceLinks(currentUserId),
        repository.observeIncomingWorkspaceLinks(currentUserEmail),
        uiSelectionFlow
    ) { snapshot, ownedLinks, incomingLinks, selection ->
        val period = selection.period
        val payrollMonth = selection.payrollMonth
        val activeIncomingOwnerIds = incomingLinks
            .filter { it.resolvedStatus() == LinkStatus.ACTIVE }
            .map { it.ownerId }
            .toSet()
        val effectiveDefaultOwnerId = WorkspacePreferencesStore.resolveEffectiveDefaultOwnerId(
            savedDefaultOwnerId = selection.defaultWorkspaceOwnerId,
            ownUserId = currentUserId,
            activeIncomingOwnerIds = activeIncomingOwnerIds
        )
        val reports = AccountingEngine.computeFullReportBundle(
            accounts = snapshot.accounts,
            vouchers = snapshot.vouchers,
            fiscalYear = snapshot.profile.fiscalYear,
            period = period
        )
        val partnerDebts = AutoPostingEngine.computePartnerDebtSummaries(
            partners = snapshot.partners,
            vouchers = snapshot.vouchers,
            fiscalYear = snapshot.profile.fiscalYear,
            period = period
        )
        val debtAlerts = DebtOverdueEngine.computeDebtAlertOverview(
            partners = snapshot.partners,
            vouchers = snapshot.vouchers,
            fiscalYear = snapshot.profile.fiscalYear
        )
        val contractAlerts = ContractExpiryEngine.computeContractAlertOverview(
            contracts = snapshot.contracts
        )
        val cashFlowForecast = CashFlowForecastEngine.computeSixMonthForecast(
            partners = snapshot.partners,
            vouchers = snapshot.vouchers,
            fiscalYear = snapshot.profile.fiscalYear,
            openingCashBalance = reports.balanceSheet.cashAndEquivalentsClosing
        )
        val warehouseReport = WarehouseEngine.computeBacklogReport(
            orders = snapshot.warehouseOrders,
            issues = snapshot.warehouseIssues
        )
        val pendingCount = incomingLinks.count { it.resolvedStatus() == LinkStatus.PENDING }
        val monthlyPayroll = PayrollEngine.computeMonthlyPayroll(
            employees = snapshot.employees,
            attendanceList = snapshot.attendanceRecords,
            year = snapshot.profile.fiscalYear,
            month = payrollMonth
        )
        AccountingUiState.Success(
            AccountingDashboardModel(
                activeWorkspaceOwnerId = snapshot.workspaceOwnerId,
                defaultWorkspaceOwnerId = effectiveDefaultOwnerId,
                isOwnWorkspace = snapshot.workspaceOwnerId == currentUserId,
                currentRole = snapshot.role,
                currentPermissions = snapshot.permissions,
                currentUserEmail = currentUserEmail,
                profile = snapshot.profile,
                accounts = snapshot.accounts,
                partners = snapshot.partners,
                partnerDebts = partnerDebts,
                vouchers = snapshot.vouchers,
                selectedPeriod = period,
                reports = reports,
                ownedLinks = ownedLinks,
                incomingLinks = incomingLinks,
                pendingInviteCount = pendingCount,
                employees = snapshot.employees,
                attendanceRecords = snapshot.attendanceRecords,
                products = snapshot.products,
                contracts = snapshot.contracts,
                warehouseOrders = snapshot.warehouseOrders,
                warehouseIssues = snapshot.warehouseIssues,
                warehouseReport = warehouseReport,
                selectedPayrollMonth = payrollMonth,
                monthlyPayroll = monthlyPayroll,
                debtAlerts = debtAlerts,
                contractAlerts = contractAlerts,
                cashFlowForecast = cashFlowForecast
            )
        ) as AccountingUiState
    }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing accounting data", rootError)
            emit(
                AccountingUiState.Error(
                    toVietnameseErrorMessage(rootError, "Không thể đồng bộ dữ liệu kế toán từ máy chủ.")
                )
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = AccountingUiState.Loading
        )

    private fun currentEffectiveRole(): WorkspaceRole {
        val successState = uiState.value as? AccountingUiState.Success
        return successState?.data?.currentRole
            ?: if (_activeWorkspaceOwnerId.value == currentUserId) WorkspaceRole.OWNER else WorkspaceRole.VIEWER
    }

    private fun currentEffectivePermissions(): WorkspacePermissions {
        val successState = uiState.value as? AccountingUiState.Success
        return successState?.data?.currentPermissions
            ?: if (_activeWorkspaceOwnerId.value == currentUserId) {
                WorkspacePermissions.OWNER_DEFAULTS
            } else {
                WorkspacePermissions.VIEWER_DEFAULTS
            }
    }

    fun selectPeriod(period: ReportPeriod) {
        _selectedPeriod.value = period
    }

    fun selectPayrollMonth(month: Int) {
        _selectedPayrollMonth.value = month.coerceIn(1, 12)
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun clearTeamFeedback() {
        _teamFeedback.value = null
    }

    fun switchWorkspace(ownerId: String, companyLabel: String? = null) {
        val targetId = ownerId.ifBlank { currentUserId }
        if (_activeWorkspaceOwnerId.value == targetId) return
        _activeWorkspaceOwnerId.value = targetId
        _snackbarMessage.value = if (targetId == currentUserId) {
            "Đã chuyển về sổ kế toán của bạn."
        } else {
            "Đã mở sổ liên kết ${companyLabel ?: "doanh nghiệp"}."
        }
    }

    fun setDefaultWorkspace(ownerId: String, companyLabel: String? = null) {
        val targetId = ownerId.trim().ifBlank { currentUserId }
        _defaultWorkspaceOwnerId.value = targetId
        if (_activeWorkspaceOwnerId.value != targetId) {
            _activeWorkspaceOwnerId.value = targetId
        }
        val appCtx = applicationContext
        if (appCtx != null) {
            viewModelScope.launch {
                runCatching {
                    WorkspacePreferencesStore.setDefaultWorkspaceOwnerId(appCtx, currentUserId, targetId)
                }.onFailure { err ->
                    Log.w(TAG, "Failed to persist default workspace", err)
                }
            }
        }
        val msg = if (targetId == currentUserId) {
            "Đã đặt sổ kế toán của bạn làm sổ mặc định khi mở ứng dụng."
        } else {
            "Đã đặt sổ liên kết ${companyLabel ?: "doanh nghiệp"} làm mặc định khi mở ứng dụng."
        }
        _teamFeedback.value = TeamActionFeedback(isError = false, message = msg)
        _snackbarMessage.value = msg
    }

    fun computeGeneralLedger(accountCode: String, data: AccountingDashboardModel): GeneralLedgerReport =
        AccountingEngine.computeGeneralLedger(
            accountCode = accountCode,
            accounts = data.accounts,
            vouchers = data.vouchers,
            fiscalYear = data.profile.fiscalYear,
            period = data.selectedPeriod
        )

    fun saveVoucher(voucher: AccountingVoucher, onDone: () -> Unit = {}) {
        val perms = currentEffectivePermissions()
        if (voucher.resolvedType() == VoucherType.KC) {
            if (!perms.canClosePeriod) {
                _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền kết chuyển cuối kỳ (KC)."
                return
            }
        } else if (!perms.canWriteVouchers) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền lập hoặc sửa chứng từ."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.saveVoucher(workspaceId, voucher)
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value = if (voucher.id.isBlank()) {
                    "Đã ghi sổ chứng từ ${voucher.voucherNo} và cập nhật BCTC."
                } else {
                    "Đã cập nhật chứng từ ${voucher.voucherNo}."
                }
                onDone()
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Lưu chứng từ thất bại.")
            }
        }
    }

    fun deleteVoucher(voucher: AccountingVoucher) {
        val perms = currentEffectivePermissions()
        if (!perms.canDeleteVouchers) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền xóa chứng từ."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.deleteVoucher(workspaceId, voucher.id)
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value = "Đã xóa chứng từ ${voucher.voucherNo}."
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Xóa chứng từ thất bại.")
            }
        }
    }

    fun recordDebtSettlement(
        data: AccountingDashboardModel,
        partnerName: String,
        isReceivable131: Boolean,
        amount: Long,
        payByBank: Boolean,
        voucherDate: String,
        note: String,
        onDone: () -> Unit = {}
    ) {
        val perms = currentEffectivePermissions()
        if (!perms.canWriteVouchers) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền lập chứng từ thanh toán công nợ."
            return
        }
        if (amount <= 0L) {
            _snackbarMessage.value = "Số tiền thanh toán phải lớn hơn 0 đ."
            return
        }
        val voucher = AutoPostingEngine.buildDebtSettlementVoucher(
            partnerName = partnerName,
            isReceivable131 = isReceivable131,
            amount = amount,
            payByBank = payByBank,
            voucherDate = voucherDate,
            note = note,
            nextSequence = data.vouchers.size + 1
        )
        saveVoucher(voucher, onDone)
    }

    fun saveProduct(product: ProductItem, onDone: () -> Unit = {}) {
        val perms = currentEffectivePermissions()
        if (!perms.canWritePartners) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền thêm hoặc sửa danh mục sản phẩm."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.saveProduct(workspaceId, product)
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value = if (product.id.isBlank()) {
                    "Đã thêm sản phẩm ${product.name}."
                } else {
                    "Đã cập nhật sản phẩm ${product.name}."
                }
                onDone()
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Lưu sản phẩm thất bại.")
            }
        }
    }

    fun deleteProduct(product: ProductItem) {
        val perms = currentEffectivePermissions()
        if (!perms.canDeletePartners) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền xóa sản phẩm."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.deleteProduct(workspaceId, product.id)
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value = "Đã xóa sản phẩm ${product.name}."
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Xóa sản phẩm thất bại.")
            }
        }
    }

    fun saveContract(contract: ContractRecord, onDone: () -> Unit = {}) {
        val perms = currentEffectivePermissions()
        if (!perms.canWritePartners) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền thêm hoặc sửa danh mục hợp đồng."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.saveContract(workspaceId, contract)
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value = if (contract.id.isBlank()) {
                    "Đã thêm hợp đồng ${contract.contractNo}."
                } else {
                    "Đã cập nhật hợp đồng ${contract.contractNo}."
                }
                onDone()
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Lưu hợp đồng thất bại.")
            }
        }
    }

    fun deleteContract(contract: ContractRecord) {
        val perms = currentEffectivePermissions()
        if (!perms.canDeletePartners) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền xóa hợp đồng."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.deleteContract(workspaceId, contract.id)
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value = "Đã xóa hợp đồng ${contract.contractNo}."
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Xóa hợp đồng thất bại.")
            }
        }
    }

    // --- Warehouse: Customer Dispatch Orders & Circular 99 Goods Issue Slips ---

    fun saveWarehouseOrder(order: WarehouseOrder, onDone: () -> Unit = {}) {
        val perms = currentEffectivePermissions()
        if (!perms.canWriteVouchers) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền lập hoặc sửa đơn hàng kho."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.saveWarehouseOrder(workspaceId, order)
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value = if (order.id.isBlank()) {
                    "Đã tạo đơn hàng ${order.orderNo} cho khách hàng ${order.customerName}."
                } else {
                    "Đã cập nhật đơn hàng ${order.orderNo}."
                }
                onDone()
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Lưu đơn hàng kho thất bại.")
            }
        }
    }

    fun deleteWarehouseOrder(order: WarehouseOrder) {
        val perms = currentEffectivePermissions()
        if (!perms.canDeleteVouchers) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền xóa đơn hàng kho."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.deleteWarehouseOrder(workspaceId, order.id)
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value = "Đã xóa đơn hàng ${order.orderNo}."
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Xóa đơn hàng kho thất bại.")
            }
        }
    }

    fun saveWarehouseIssue(slip: WarehouseIssueSlip, onDone: (WarehouseIssueSlip) -> Unit = {}) {
        val perms = currentEffectivePermissions()
        if (!perms.canWriteVouchers) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền lập hoặc sửa phiếu xuất kho."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.saveWarehouseIssue(workspaceId, slip)
            _isMutating.value = false
            result.onSuccess { savedId ->
                _snackbarMessage.value = if (slip.id.isBlank()) {
                    "Đã lập phiếu xuất kho ${slip.slipNo} (TT99) cho đơn hàng ${slip.orderNo}."
                } else {
                    "Đã cập nhật phiếu xuất kho ${slip.slipNo}."
                }
                onDone(slip.copy(id = savedId))
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Lưu phiếu xuất kho thất bại.")
            }
        }
    }

    fun deleteWarehouseIssue(slip: WarehouseIssueSlip) {
        val perms = currentEffectivePermissions()
        if (!perms.canDeleteVouchers) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền xóa phiếu xuất kho."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.deleteWarehouseIssue(workspaceId, slip.id)
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value = "Đã xóa phiếu xuất kho ${slip.slipNo}."
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Xóa phiếu xuất kho thất bại.")
            }
        }
    }

    fun saveCompanyProfile(
        companyName: String,
        taxCode: String,
        address: String,
        fiscalYear: Long,
        corporateTaxRate: Double,
        onDone: () -> Unit = {}
    ) {
        val role = currentEffectiveRole()
        if (!role.canEditCompanyProfile || _activeWorkspaceOwnerId.value != currentUserId) {
            _snackbarMessage.value = "Chỉ Chủ sở hữu mới có quyền chỉnh sửa thông tin doanh nghiệp."
            return
        }
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.saveCompanyProfile(
                companyName = companyName,
                taxCode = taxCode,
                address = address,
                fiscalYear = fiscalYear,
                corporateTaxRate = corporateTaxRate
            )
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value = "Đã lưu thông tin doanh nghiệp."
                onDone()
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Cập nhật thông tin thất bại.")
            }
        }
    }

    fun updateOpeningBalance(code: String, openingDebit: Long, openingCredit: Long, onDone: () -> Unit = {}) {
        val perms = currentEffectivePermissions()
        if (!perms.canManageAccounts) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền chỉnh sửa số dư đầu kỳ."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.updateAccountOpeningBalance(workspaceId, code, openingDebit, openingCredit)
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value = "Đã cập nhật số dư đầu kỳ TK $code."
                onDone()
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Cập nhật số dư thất bại.")
            }
        }
    }

    fun addCustomAccount(
        code: String,
        name: String,
        parentCode: String,
        nature: AccountNature,
        openingDebit: Long,
        openingCredit: Long,
        onDone: () -> Unit = {}
    ) {
        val perms = currentEffectivePermissions()
        if (!perms.canManageAccounts) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền mở thêm tài khoản."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.addCustomAccount(
                workspaceId, code, name, parentCode, nature, openingDebit, openingCredit
            )
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value = "Đã mở thêm tiểu khoản TK $code theo quyền tự chủ TT99."
                onDone()
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Không thể thêm tài khoản mới.")
            }
        }
    }

    fun runAutomaticPeriodClosing(data: AccountingDashboardModel) {
        if (!data.currentPermissions.canClosePeriod) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền kết chuyển cuối kỳ 911."
            return
        }
        val closingLines = AccountingEngine.generateClosingVoucherLines(
            accounts = data.accounts,
            vouchers = data.vouchers,
            fiscalYear = data.profile.fiscalYear,
            period = data.selectedPeriod,
            corporateTaxRate = data.profile.corporateTaxRate
        )
        if (closingLines.isEmpty()) {
            _snackbarMessage.value = "Không còn số dư doanh thu/chi phí chưa kết chuyển trong kỳ này."
            return
        }
        val periodEndDate = "${data.profile.fiscalYear}-%02d-28".format(data.selectedPeriod.endMonth)
        val kcNo = "KC-${data.profile.fiscalYear}-${data.selectedPeriod.shortCode}"
        val closingVoucher = AccountingVoucher(
            voucherNo = kcNo,
            voucherType = VoucherType.KC.name,
            voucherDate = periodEndDate,
            description = "Kết chuyển xác định kết quả kinh doanh & thuế TNDN (${data.selectedPeriod.displayLabel(data.profile.fiscalYear)})",
            partnerName = "Nội bộ",
            referenceNo = "TT99-911",
            cashFlowCode = "",
            status = VoucherStatus.POSTED.name,
            totalAmount = closingLines.sumOf { it.amount },
            lines = closingLines
        )
        saveVoucher(closingVoucher)
    }

    fun loadSamplePeriodData(fiscalYear: Long) {
        if (_activeWorkspaceOwnerId.value != currentUserId) {
            _snackbarMessage.value = "Chỉ Chủ sở hữu mới có thể nạp bộ dữ liệu mẫu trên sổ của mình."
            return
        }
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.loadSamplePeriodData(fiscalYear)
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value = "Đã nạp bộ dữ liệu mẫu 1 kỳ kế toán chuẩn Thông tư 99."
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Không thể nạp dữ liệu mẫu.")
            }
        }
    }

    fun savePartner(partner: BusinessPartner, onDone: () -> Unit = {}) {
        val perms = currentEffectivePermissions()
        if (!perms.canWritePartners) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền thêm hoặc sửa đối tượng KH/NCC."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.savePartner(workspaceId, partner)
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value = "Đã lưu đối tượng ${partner.partnerCode} — ${partner.name}."
                onDone()
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Lưu đối tượng thất bại.")
            }
        }
    }

    fun deletePartner(partner: BusinessPartner) {
        val perms = currentEffectivePermissions()
        if (!perms.canDeletePartners) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền xóa đối tượng KH/NCC."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.deletePartner(workspaceId, partner.id)
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value = "Đã xóa đối tượng ${partner.partnerCode}."
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Xóa đối tượng thất bại.")
            }
        }
    }

    // --- Employees, Social Insurance (BHXH), Timekeeping & Payroll Auto-Posting ---

    fun saveEmployee(employee: EmployeeRecord, onDone: () -> Unit = {}) {
        val perms = currentEffectivePermissions()
        if (!perms.canWritePartners) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền thêm hoặc sửa hồ sơ nhân viên."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.saveEmployee(workspaceId, employee)
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value = "Đã lưu nhân viên ${employee.employeeCode} — ${employee.fullName}."
                onDone()
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Lưu hồ sơ nhân viên thất bại.")
            }
        }
    }

    fun deleteEmployee(employee: EmployeeRecord) {
        val perms = currentEffectivePermissions()
        if (!perms.canDeletePartners) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền xóa nhân viên."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.deleteEmployee(workspaceId, employee.id)
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value = "Đã xóa nhân viên ${employee.employeeCode}."
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Xóa nhân viên thất bại.")
            }
        }
    }

    fun saveAttendance(record: AttendanceRecord, onDone: () -> Unit = {}) {
        val perms = currentEffectivePermissions()
        if (!perms.canWriteVouchers) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền chấm công."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.saveAttendance(workspaceId, record)
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value = "Đã lưu bảng chấm công tháng ${record.month}/${record.year}."
                onDone()
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Lưu chấm công thất bại.")
            }
        }
    }

    fun markFullAttendanceForMonth(data: AccountingDashboardModel, standardWorkDays: Double = 26.0) {
        if (!data.currentPermissions.canWriteVouchers) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền chấm công."
            return
        }
        if (data.employees.none { it.active }) {
            _snackbarMessage.value = "Chưa có nhân viên đang làm việc để chấm công."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        val existingIds = data.attendanceRecords.map { it.id }.toSet()
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.markFullAttendanceForMonth(
                workspaceOwnerId = workspaceId,
                employees = data.employees,
                existingAttendanceIds = existingIds,
                year = data.profile.fiscalYear,
                month = data.selectedPayrollMonth,
                standardWorkDays = standardWorkDays
            )
            _isMutating.value = false
            result.onSuccess {
                val workDays = PayrollEngine.buildDefaultDailyMarks(
                    data.profile.fiscalYear,
                    data.selectedPayrollMonth
                ).values.count { it == DailyAttendanceCode.X.name }
                _snackbarMessage.value =
                    "Đã chấm đủ $workDays ngày công (T2–T7) tháng ${data.selectedPayrollMonth}/${data.profile.fiscalYear} cho toàn bộ nhân viên."
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Chấm công hàng loạt thất bại.")
            }
        }
    }

    fun markDayForAllEmployees(
        data: AccountingDashboardModel,
        day: Int,
        code: DailyAttendanceCode
    ) {
        if (!data.currentPermissions.canWriteVouchers) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền chấm công."
            return
        }
        if (data.employees.none { it.active }) {
            _snackbarMessage.value = "Chưa có nhân viên đang làm việc để chấm công."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        val existingByEmp = data.attendanceRecords
            .filter { it.year == data.profile.fiscalYear && it.month == data.selectedPayrollMonth.toLong() }
            .associateBy { it.employeeId }
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.markDayForAllEmployees(
                workspaceOwnerId = workspaceId,
                employees = data.employees,
                existingAttendanceByEmp = existingByEmp,
                year = data.profile.fiscalYear,
                month = data.selectedPayrollMonth,
                day = day,
                code = code
            )
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value =
                    "Đã chấm \"${code.shortSymbol} (${code.labelVi})\" ngày $day/${data.selectedPayrollMonth} cho toàn bộ nhân viên."
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Chấm công ngày $day thất bại.")
            }
        }
    }

    fun loadSampleEmployees() {
        val perms = currentEffectivePermissions()
        if (!perms.canWritePartners) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền thêm nhân viên."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.loadSampleEmployees(workspaceId)
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value = "Đã nạp danh sách 4 nhân viên mẫu kèm mức đóng BHXH."
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Không thể nạp nhân viên mẫu.")
            }
        }
    }

    fun applyInsuranceModeToAllEmployees(
        data: AccountingDashboardModel,
        mode: InsuranceContributionMode
    ) {
        if (!data.currentPermissions.canWritePartners) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền thay đổi chế độ đóng BHXH."
            return
        }
        if (data.employees.isEmpty()) {
            _snackbarMessage.value = "Chưa có nhân viên trong danh sách để áp dụng chế độ đóng BHXH."
            return
        }
        val workspaceId = _activeWorkspaceOwnerId.value
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.updateAllEmployeesInsuranceMode(workspaceId, data.employees, mode)
            _isMutating.value = false
            result.onSuccess {
                _snackbarMessage.value = "Đã áp dụng chế độ \"${mode.labelVi}\" cho toàn bộ ${data.employees.size} nhân viên."
            }.onFailure { err ->
                _snackbarMessage.value = toVietnameseErrorMessage(err, "Không thể cập nhật chế độ đóng BHXH.")
            }
        }
    }

    fun postPayrollAccrualVoucher(data: AccountingDashboardModel) {
        if (!data.currentPermissions.canWriteVouchers) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền hạch toán chứng từ lương."
            return
        }
        val voucher = PayrollEngine.buildPayrollAccrualVoucher(data.monthlyPayroll)
        if (voucher == null) {
            _snackbarMessage.value = "Chưa có dữ liệu bảng lương tháng ${data.selectedPayrollMonth} để hạch toán."
            return
        }
        saveVoucher(voucher)
    }

    fun postSalaryPaymentVoucher(data: AccountingDashboardModel, payByBank: Boolean = true) {
        if (!data.currentPermissions.canWriteVouchers) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền lập chứng từ chi lương."
            return
        }
        val voucher = PayrollEngine.buildSalaryPaymentVoucher(data.monthlyPayroll, payByBank)
        if (voucher == null) {
            _snackbarMessage.value = "Tổng lương thực lĩnh tháng ${data.selectedPayrollMonth} bằng 0."
            return
        }
        saveVoucher(voucher)
    }

    fun postInsuranceRemittanceVoucher(data: AccountingDashboardModel, payByBank: Boolean = true) {
        if (!data.currentPermissions.canWriteVouchers) {
            _snackbarMessage.value = "Tài khoản của bạn chưa được cấp quyền lập chứng từ nộp BHXH."
            return
        }
        val voucher = PayrollEngine.buildInsuranceRemittanceVoucher(data.monthlyPayroll, payByBank)
        if (voucher == null) {
            _snackbarMessage.value = "Không có khoản BHXH/BHYT/BHTN phải nộp trong tháng ${data.selectedPayrollMonth}."
            return
        }
        saveVoucher(voucher)
    }

    // --- Gmail User Linking & Customizable Permission Actions ---

    fun inviteMemberByGmail(
        companyName: String,
        memberEmail: String,
        memberDisplayName: String,
        role: WorkspaceRole,
        permissions: WorkspacePermissions,
        onDone: () -> Unit = {}
    ) {
        if (_activeWorkspaceOwnerId.value != currentUserId) {
            val msg = "Vui lòng chuyển về sổ của bạn để mời thành viên liên kết."
            _teamFeedback.value = TeamActionFeedback(isError = true, message = msg)
            _snackbarMessage.value = msg
            return
        }
        viewModelScope.launch {
            _teamFeedback.value = null
            _isMutating.value = true
            val effectiveRole = permissions.matchingPresetRole().takeIf { role == WorkspaceRole.CUSTOM } ?: role
            val result = repository.inviteMemberByGmail(
                companyName = companyName,
                memberEmail = memberEmail,
                memberDisplayName = memberDisplayName,
                role = effectiveRole,
                permissions = permissions
            )
            _isMutating.value = false
            result.onSuccess {
                val msg = "Đã gửi liên kết đến ${memberEmail.trim().lowercase()} (${effectiveRole.labelVi} • ${permissions.enabledCount()}/7 quyền)."
                _teamFeedback.value = TeamActionFeedback(isError = false, message = msg)
                _snackbarMessage.value = msg
                onDone()
            }.onFailure { err ->
                val msg = toVietnameseErrorMessage(err, "Không thể gửi liên kết Gmail.")
                _teamFeedback.value = TeamActionFeedback(isError = true, message = msg)
                _snackbarMessage.value = msg
            }
        }
    }

    fun updateMemberPermissions(
        link: WorkspaceLink,
        newRole: WorkspaceRole,
        newPermissions: WorkspacePermissions
    ) {
        viewModelScope.launch {
            _teamFeedback.value = null
            _isMutating.value = true
            val effectiveRole = newPermissions.matchingPresetRole()
            val result = repository.updateLinkedMemberPermissions(link, effectiveRole, newPermissions)
            _isMutating.value = false
            result.onSuccess {
                val msg = "Đã lưu tùy chọn phân quyền (${effectiveRole.labelVi} • ${newPermissions.enabledCount()}/7 quyền) cho ${link.memberEmail}."
                _teamFeedback.value = TeamActionFeedback(isError = false, message = msg)
                _snackbarMessage.value = msg
            }.onFailure { err ->
                val msg = toVietnameseErrorMessage(err, "Không thể thay đổi quyền thành viên.")
                _teamFeedback.value = TeamActionFeedback(isError = true, message = msg)
                _snackbarMessage.value = msg
            }
        }
    }

    fun revokeMember(link: WorkspaceLink) {
        viewModelScope.launch {
            _teamFeedback.value = null
            _isMutating.value = true
            val result = repository.revokeLinkedMember(link)
            _isMutating.value = false
            result.onSuccess {
                val msg = "Đã thu hồi quyền truy cập của ${link.memberEmail}."
                _teamFeedback.value = TeamActionFeedback(isError = false, message = msg)
                _snackbarMessage.value = msg
            }.onFailure { err ->
                val msg = toVietnameseErrorMessage(err, "Không thể thu hồi liên kết.")
                _teamFeedback.value = TeamActionFeedback(isError = true, message = msg)
                _snackbarMessage.value = msg
            }
        }
    }

    fun acceptInvitation(link: WorkspaceLink) {
        viewModelScope.launch {
            _teamFeedback.value = null
            _isMutating.value = true
            val result = repository.acceptWorkspaceInvitation(link, currentUserDisplayName)
            _isMutating.value = false
            result.onSuccess {
                val msg = "Đã liên kết sổ ${link.companyName} (${link.resolvedRole().labelVi}). Bạn có thể mở sổ ngay."
                _teamFeedback.value = TeamActionFeedback(isError = false, message = msg)
                _snackbarMessage.value = msg
            }.onFailure { err ->
                val msg = toVietnameseErrorMessage(err, "Không thể chấp nhận lời mời liên kết.")
                _teamFeedback.value = TeamActionFeedback(isError = true, message = msg)
                _snackbarMessage.value = msg
            }
        }
    }

    fun declineOrLeaveWorkspace(link: WorkspaceLink) {
        val wasViewingThis = _activeWorkspaceOwnerId.value == link.ownerId
        if (wasViewingThis) {
            _activeWorkspaceOwnerId.value = currentUserId
        }
        clearRevokedDefaultWorkspace(link.ownerId)
        viewModelScope.launch {
            _teamFeedback.value = null
            _isMutating.value = true
            val result = repository.declineOrLeaveWorkspace(link)
            _isMutating.value = false
            result.onSuccess {
                val msg = if (link.resolvedStatus() == LinkStatus.PENDING) {
                    "Đã từ chối lời mời liên kết từ ${link.companyName}."
                } else {
                    "Đã rời khỏi sổ kế toán ${link.companyName}."
                }
                _teamFeedback.value = TeamActionFeedback(isError = false, message = msg)
                _snackbarMessage.value = msg
            }.onFailure { err ->
                val msg = toVietnameseErrorMessage(err, "Không thể cập nhật trạng thái liên kết.")
                _teamFeedback.value = TeamActionFeedback(isError = true, message = msg)
                _snackbarMessage.value = msg
            }
        }
    }

    fun buildExportCsv(data: AccountingDashboardModel): String =
        AccountingEngine.exportFinancialReportsCsv(
            profile = data.profile,
            bundle = data.reports,
            periodLabel = data.selectedPeriod.displayLabel(data.profile.fiscalYear)
        )

    private companion object {
        const val TAG = "AccountingVM"
    }
}
