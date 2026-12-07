package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.drive.GoogleDriveImageService
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AccountNature
import com.example.data.model.AccountingVoucher
import com.example.data.model.AttendanceRecord
import com.example.data.model.BusinessPartner
import com.example.data.model.Circular99ChartOfAccounts
import com.example.data.model.CompanyProfile
import com.example.data.model.ContractCategory
import com.example.data.model.ContractRecord
import com.example.data.model.ContractTermType
import com.example.data.model.DailyAttendanceCode
import com.example.data.model.EmployeeRecord
import com.example.data.model.InsuranceContributionMode
import com.example.data.model.JournalLine
import com.example.data.model.LedgerAccount
import com.example.data.model.LinkStatus
import com.example.data.model.ProductItem
import com.example.data.model.SalesContractDirection
import com.example.data.model.WarehouseIssueLine
import com.example.data.model.WarehouseIssueSlip
import com.example.data.model.WarehouseOrder
import com.example.data.model.WarehouseOrderLine
import com.example.data.model.WarehouseOrderStatus
import com.example.data.model.WeightUnit
import com.example.data.model.WorkspaceLink
import com.example.data.model.WorkspaceMember
import com.example.data.model.WorkspacePermissions
import com.example.data.model.WorkspaceRole
import com.example.domain.PayrollEngine
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AccountingRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "Người dùng cần đăng nhập Google trước khi truy cập dữ liệu kế toán." }
        return uid
    }

    private fun requireVerifiedEmailLower(): String {
        val rawEmail = auth.currentUser?.email?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.providerData?.firstOrNull { !it.email.isNullOrBlank() }?.email
        val email = rawEmail?.trim()?.lowercase()
        check(!email.isNullOrBlank()) { "Tài khoản Google chưa có địa chỉ Gmail hợp lệ." }
        return email
    }

    private fun buildDeterministicLinkId(ownerId: String, memberEmailLower: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$ownerId::$memberEmailLower".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(24)
        val safeOwner = ownerId.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(64)
        return "lnk_${safeOwner}_$digest"
    }

    fun observeCompanyProfile(workspaceOwnerId: String): Flow<CompanyProfile?> = flow {
        val path = "users/$workspaceOwnerId"
        emitAll(
            db.collection("users").document(workspaceOwnerId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            CompanyProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser != null) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeAccounts(workspaceOwnerId: String): Flow<List<LedgerAccount>> = flow {
        val path = "users/$workspaceOwnerId/accounts"
        emitAll(
            db.collection("users").document(workspaceOwnerId).collection("accounts")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        LedgerAccount::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.code }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser != null) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeVouchers(workspaceOwnerId: String): Flow<List<AccountingVoucher>> = flow {
        val path = "users/$workspaceOwnerId/vouchers"
        emitAll(
            db.collection("users").document(workspaceOwnerId).collection("vouchers")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AccountingVoucher::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<AccountingVoucher> { it.voucherDate }
                            .thenByDescending { it.voucherNo }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser != null) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observePartners(workspaceOwnerId: String): Flow<List<BusinessPartner>> = flow {
        val path = "users/$workspaceOwnerId/partners"
        emitAll(
            db.collection("users").document(workspaceOwnerId).collection("partners")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BusinessPartner::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.partnerCode }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser != null) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeProducts(workspaceOwnerId: String): Flow<List<ProductItem>> = flow {
        val path = "users/$workspaceOwnerId/products"
        emitAll(
            db.collection("users").document(workspaceOwnerId).collection("products")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ProductItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.productCode }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser != null) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeContracts(workspaceOwnerId: String): Flow<List<ContractRecord>> = flow {
        val path = "users/$workspaceOwnerId/contracts"
        emitAll(
            db.collection("users").document(workspaceOwnerId).collection("contracts")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ContractRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<ContractRecord> { if (it.isActive()) 0 else 1 }
                            .thenBy { if (it.isIndefiniteTerm()) 1 else 0 }
                            .thenBy { it.endDate.ifBlank { "9999-12-31" } }
                            .thenBy { it.contractNo }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser != null) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeWarehouseOrders(workspaceOwnerId: String): Flow<List<WarehouseOrder>> = flow {
        val path = "users/$workspaceOwnerId/warehouseOrders"
        emitAll(
            db.collection("users").document(workspaceOwnerId).collection("warehouseOrders")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WarehouseOrder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<WarehouseOrder> { it.orderDate }
                            .thenByDescending { it.orderNo }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser != null) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeWarehouseIssues(workspaceOwnerId: String): Flow<List<WarehouseIssueSlip>> = flow {
        val path = "users/$workspaceOwnerId/warehouseIssues"
        emitAll(
            db.collection("users").document(workspaceOwnerId).collection("warehouseIssues")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WarehouseIssueSlip::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<WarehouseIssueSlip> { it.issueDate }
                            .thenByDescending { it.slipNo }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser != null) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeEmployees(workspaceOwnerId: String): Flow<List<EmployeeRecord>> = flow {
        val path = "users/$workspaceOwnerId/employees"
        emitAll(
            db.collection("users").document(workspaceOwnerId).collection("employees")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        EmployeeRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.employeeCode }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser != null) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAttendance(workspaceOwnerId: String): Flow<List<AttendanceRecord>> = flow {
        val path = "users/$workspaceOwnerId/attendance"
        emitAll(
            db.collection("users").document(workspaceOwnerId).collection("attendance")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AttendanceRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser != null) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeOwnedWorkspaceLinks(ownerId: String): Flow<List<WorkspaceLink>> = flow {
        val path = "workspaceLinks(ownerId=$ownerId)"
        emitAll(
            db.collection("workspaceLinks")
                .whereEqualTo("ownerId", ownerId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WorkspaceLink::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.memberEmail }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == ownerId) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    emit(emptyList())
                }
        )
    }

    fun observeIncomingWorkspaceLinks(memberEmailLower: String): Flow<List<WorkspaceLink>> {
        val cleanEmail = memberEmailLower.trim().lowercase()
        if (cleanEmail.isBlank()) return flowOf(emptyList())
        return flow {
            val path = "workspaceLinks(memberEmail=$cleanEmail)"
            emitAll(
                db.collection("workspaceLinks")
                    .whereEqualTo("memberEmail", cleanEmail)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            WorkspaceLink::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                            .filter { it.resolvedStatus() != LinkStatus.REVOKED }
                            .sortedBy { it.companyName }
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val ex = firestoreError ?: (error as? Exception)
                        if (ex != null && auth.currentUser != null) {
                            handleFirestoreError(ex, OperationType.LIST, path)
                        }
                        emit(emptyList())
                    }
            )
        }
    }

    fun observeMyMembership(workspaceOwnerId: String, currentUserId: String): Flow<WorkspaceMember?> {
        if (workspaceOwnerId == currentUserId) return flowOf(null)
        return flow {
            val path = "users/$workspaceOwnerId/members/$currentUserId"
            emitAll(
                db.collection("users").document(workspaceOwnerId)
                    .collection("members").document(currentUserId)
                    .snapshots()
                    .map { snap ->
                        if (snap.exists()) {
                            snap.toObject(
                                WorkspaceMember::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        } else null
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val ex = firestoreError ?: (error as? Exception)
                        if (ex != null && auth.currentUser != null) {
                            handleFirestoreError(ex, OperationType.GET, path)
                        }
                        emit(null)
                    }
            )
        }
    }

    suspend fun ensureInitialized(userId: String, defaultCompanyName: String): Result<Unit> {
        val userDocPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Tài khoản đăng nhập không khớp." }

            val userDocRef = db.collection("users").document(uid)
            val userSnap = userDocRef.get().await()
            if (!userSnap.exists()) {
                val safeName = defaultCompanyName.trim().ifBlank { "Doanh nghiệp của tôi" }.take(120)
                userDocRef.set(
                    mapOf(
                        "userId" to uid,
                        "companyName" to safeName,
                        "taxCode" to "",
                        "address" to "",
                        "fiscalYear" to 2026L,
                        "accountingCurrency" to "VND",
                        "corporateTaxRate" to 20.0,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val existingAccounts = userDocRef.collection("accounts").limit(1).get().await()
            if (existingAccounts.isEmpty) {
                val batch = db.batch()
                Circular99ChartOfAccounts.defaultAccounts.forEach { seed ->
                    val accRef = userDocRef.collection("accounts").document(seed.code)
                    batch.set(
                        accRef,
                        mapOf(
                            "userId" to uid,
                            "code" to seed.code,
                            "name" to seed.name,
                            "parentCode" to seed.parentCode,
                            "accountClass" to seed.accountClass,
                            "nature" to seed.nature.name,
                            "openingDebit" to 0L,
                            "openingCredit" to 0L,
                            "customAccount" to false,
                            "tt99Note" to seed.tt99Note,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userDocPath)
            Result.failure(e)
        }
    }

    suspend fun saveCompanyProfile(
        companyName: String,
        taxCode: String,
        address: String,
        fiscalYear: Long,
        corporateTaxRate: Double
    ): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            val cleanName = companyName.trim().take(120)
            require(cleanName.isNotEmpty()) { "Tên doanh nghiệp không được để trống." }
            val safeYear = fiscalYear.coerceIn(2020L, 2100L)
            val safeTax = corporateTaxRate.coerceIn(0.0, 50.0)

            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "companyName" to cleanName,
                        "taxCode" to taxCode.trim().take(30),
                        "address" to address.trim().take(250),
                        "fiscalYear" to safeYear,
                        "corporateTaxRate" to safeTax,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "companyName" to cleanName,
                        "taxCode" to taxCode.trim().take(30),
                        "address" to address.trim().take(250),
                        "fiscalYear" to safeYear,
                        "accountingCurrency" to "VND",
                        "corporateTaxRate" to safeTax,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateAccountOpeningBalance(
        workspaceOwnerId: String,
        accountCode: String,
        openingDebit: Long,
        openingCredit: Long
    ): Result<Unit> {
        var docPath = "users/$workspaceOwnerId/accounts/$accountCode"
        return try {
            requireUserId()
            val cleanCode = accountCode.trim()
            require(cleanCode.matches(Regex("^[0-9A-Za-z]{3,12}$"))) { "Số hiệu tài khoản không hợp lệ." }
            require(openingDebit in 0L..1_000_000_000_000_000L && openingCredit in 0L..1_000_000_000_000_000L) {
                "Số dư đầu kỳ vượt quá giới hạn cho phép."
            }
            docPath = "users/$workspaceOwnerId/accounts/$cleanCode"
            db.collection("users").document(workspaceOwnerId).collection("accounts").document(cleanCode)
                .update(
                    mapOf(
                        "openingDebit" to openingDebit,
                        "openingCredit" to openingCredit,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addCustomAccount(
        workspaceOwnerId: String,
        code: String,
        name: String,
        parentCode: String,
        nature: AccountNature,
        openingDebit: Long,
        openingCredit: Long
    ): Result<Unit> {
        var docPath = "users/$workspaceOwnerId/accounts/$code"
        return try {
            requireUserId()
            val cleanCode = code.trim()
            val cleanName = name.trim().take(160)
            require(cleanCode.matches(Regex("^[0-9A-Za-z]{3,12}$"))) {
                "Mã tài khoản phải gồm 3–12 ký tự chữ/số (VD: 11211, 13101)."
            }
            require(cleanName.isNotEmpty()) { "Tên tài khoản không được để trống." }
            val cls = cleanCode.first().digitToIntOrNull()?.coerceIn(1, 9)?.toLong() ?: 1L
            docPath = "users/$workspaceOwnerId/accounts/$cleanCode"

            db.collection("users").document(workspaceOwnerId).collection("accounts").document(cleanCode)
                .set(
                    mapOf(
                        "userId" to workspaceOwnerId,
                        "code" to cleanCode,
                        "name" to cleanName,
                        "parentCode" to parentCode.trim().take(12),
                        "accountClass" to cls,
                        "nature" to nature.name,
                        "openingDebit" to openingDebit.coerceAtLeast(0L),
                        "openingCredit" to openingCredit.coerceAtLeast(0L),
                        "customAccount" to true,
                        "tt99Note" to "Tiểu khoản doanh nghiệp tự mở (Quyền tự chủ TT99)",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveVoucher(workspaceOwnerId: String, voucher: AccountingVoucher): Result<Unit> {
        var docPath = "users/$workspaceOwnerId/vouchers"
        return try {
            requireUserId()
            val validLines = voucher.lines.filter {
                it.debitAccount.isNotBlank() && it.creditAccount.isNotBlank() && it.amount > 0L
            }
            require(validLines.isNotEmpty() && validLines.size <= 30) {
                "Chứng từ cần từ 1 đến 30 dòng định khoản hợp lệ (TK Nợ, TK Có và Số tiền > 0)."
            }
            val cleanNo = voucher.voucherNo.trim().take(40)
            require(cleanNo.isNotEmpty()) { "Số chứng từ không được để trống." }
            val cleanDesc = voucher.description.trim().take(300)
            require(cleanDesc.isNotEmpty()) { "Diễn giải chứng từ không được để trống." }
            val cleanDate = voucher.voucherDate.trim()
            require(cleanDate.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) {
                "Ngày chứng từ phải theo định dạng Năm-Tháng-Ngày (VD: 2026-03-28)."
            }
            val cleanDueDate = voucher.dueDate.trim()
            require(cleanDueDate.isEmpty() || cleanDueDate.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) {
                "Hạn thanh toán phải theo định dạng Năm-Tháng-Ngày (VD: 2026-04-28)."
            }
            val totalAmount = validLines.sumOf { it.amount }
            val lineMaps = validLines.map { it.toMap() }

            val collectionRef = db.collection("users").document(workspaceOwnerId).collection("vouchers")
            if (voucher.id.isBlank()) {
                val docRef = collectionRef.document()
                docPath = docRef.path
                docRef.set(
                    mapOf(
                        "userId" to workspaceOwnerId,
                        "voucherNo" to cleanNo,
                        "voucherType" to voucher.voucherType,
                        "voucherDate" to cleanDate,
                        "dueDate" to cleanDueDate,
                        "description" to cleanDesc,
                        "partnerName" to voucher.partnerName.trim().take(120),
                        "referenceNo" to voucher.referenceNo.trim().take(60),
                        "cashFlowCode" to voucher.cashFlowCode.trim().take(10),
                        "status" to voucher.status,
                        "totalAmount" to totalAmount,
                        "lines" to lineMaps,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val docRef = collectionRef.document(voucher.id)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "voucherNo" to cleanNo,
                        "voucherType" to voucher.voucherType,
                        "voucherDate" to cleanDate,
                        "dueDate" to cleanDueDate,
                        "description" to cleanDesc,
                        "partnerName" to voucher.partnerName.trim().take(120),
                        "referenceNo" to voucher.referenceNo.trim().take(60),
                        "cashFlowCode" to voucher.cashFlowCode.trim().take(10),
                        "status" to voucher.status,
                        "totalAmount" to totalAmount,
                        "lines" to lineMaps,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteVoucher(workspaceOwnerId: String, voucherId: String): Result<Unit> {
        var docPath = "users/$workspaceOwnerId/vouchers/$voucherId"
        return try {
            requireUserId()
            require(voucherId.isNotBlank()) { "Mã chứng từ không hợp lệ." }
            val docRef = db.collection("users").document(workspaceOwnerId).collection("vouchers").document(voucherId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun savePartner(workspaceOwnerId: String, partner: BusinessPartner): Result<Unit> {
        var docPath = "users/$workspaceOwnerId/partners"
        return try {
            requireUserId()
            val cleanCode = partner.partnerCode.trim().uppercase().take(24)
            require(cleanCode.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
                "Mã đối tượng chỉ gồm chữ, số, gạch ngang (VD: KH001, NCC001)."
            }
            val cleanName = partner.name.trim().take(140)
            require(cleanName.isNotEmpty()) { "Tên khách hàng / nhà cung cấp không được để trống." }
            val cleanDefaultAcc = partner.defaultAccount.trim().ifBlank { partner.resolvedType().defaultAccount }
            require(cleanDefaultAcc.matches(Regex("^[0-9A-Za-z]{3,12}$"))) {
                "Tài khoản công nợ mặc định không hợp lệ."
            }

            val safeOpeningAr = partner.openingReceivable.coerceIn(0L, 1_000_000_000_000L)
            val safeOpeningAp = partner.openingPayable.coerceIn(0L, 1_000_000_000_000L)
            val safePaymentTermDays = partner.paymentTermDays.coerceIn(0L, 365L)

            val colRef = db.collection("users").document(workspaceOwnerId).collection("partners")
            if (partner.id.isBlank()) {
                val docRef = colRef.document()
                docPath = docRef.path
                docRef.set(
                    mapOf(
                        "userId" to workspaceOwnerId,
                        "partnerCode" to cleanCode,
                        "name" to cleanName,
                        "partnerType" to partner.partnerType,
                        "taxCode" to partner.taxCode.trim().take(30),
                        "phone" to partner.phone.trim().take(30),
                        "address" to partner.address.trim().take(220),
                        "defaultAccount" to cleanDefaultAcc,
                        "openingReceivable" to safeOpeningAr,
                        "openingPayable" to safeOpeningAp,
                        "paymentTermDays" to safePaymentTermDays,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val docRef = colRef.document(partner.id)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "partnerCode" to cleanCode,
                        "name" to cleanName,
                        "partnerType" to partner.partnerType,
                        "taxCode" to partner.taxCode.trim().take(30),
                        "phone" to partner.phone.trim().take(30),
                        "address" to partner.address.trim().take(220),
                        "defaultAccount" to cleanDefaultAcc,
                        "openingReceivable" to safeOpeningAr,
                        "openingPayable" to safeOpeningAp,
                        "paymentTermDays" to safePaymentTermDays,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePartner(workspaceOwnerId: String, partnerId: String): Result<Unit> {
        var docPath = "users/$workspaceOwnerId/partners/$partnerId"
        return try {
            requireUserId()
            require(partnerId.isNotBlank()) { "Mã đối tượng không hợp lệ." }
            val docRef = db.collection("users").document(workspaceOwnerId).collection("partners").document(partnerId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveProduct(workspaceOwnerId: String, product: ProductItem): Result<Unit> {
        var docPath = "users/$workspaceOwnerId/products"
        return try {
            requireUserId()
            val cleanCode = product.productCode.trim().uppercase().take(32)
            require(cleanCode.matches(Regex("^[a-zA-Z0-9_\\-\\.]+$"))) {
                "Mã sản phẩm chỉ gồm chữ, số, dấu gạch ngang hoặc dấu chấm (VD: SP-001)."
            }
            val cleanName = product.name.trim().take(160)
            require(cleanName.isNotEmpty()) { "Tên sản phẩm không được để trống." }
            val safeWeight = product.weightValue.coerceIn(0.0, 10_000_000.0)
            val safeWeightUnit = product.resolvedWeightUnit().name
            val normalizedDrive = GoogleDriveImageService
                .validateAndNormalizeDriveUrl(product.imageDriveUrl)
                .getOrThrow()
            val safeDriveUrl = normalizedDrive?.viewUrl ?: ""
            val safeDriveFileId = normalizedDrive?.fileId ?: ""
            // Keep imageBase64 empty whenever a Google Drive link is stored so Firestore stays lightweight
            val safeImage = if (safeDriveUrl.isNotBlank()) "" else product.imageBase64.trim()
            require(safeImage.length <= 300_000) {
                "Ảnh sản phẩm vượt quá dung lượng cho phép. Vui lòng tải lên Google Drive."
            }
            val safePrice = product.unitPrice.coerceIn(0L, 1_000_000_000_000L)

            val colRef = db.collection("users").document(workspaceOwnerId).collection("products")
            if (product.id.isBlank()) {
                val docRef = colRef.document()
                docPath = docRef.path
                docRef.set(
                    mapOf(
                        "userId" to workspaceOwnerId,
                        "productCode" to cleanCode,
                        "name" to cleanName,
                        "weightValue" to safeWeight,
                        "weightUnit" to safeWeightUnit,
                        "imageBase64" to safeImage,
                        "imageDriveUrl" to safeDriveUrl,
                        "imageDriveFileId" to safeDriveFileId,
                        "customerId" to product.customerId.trim().take(128),
                        "customerName" to product.customerName.trim().take(140),
                        "unitLabel" to product.unitLabel.trim().ifBlank { "Cái" }.take(30),
                        "unitPrice" to safePrice,
                        "notes" to product.notes.trim().take(400),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val docRef = colRef.document(product.id)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "productCode" to cleanCode,
                        "name" to cleanName,
                        "weightValue" to safeWeight,
                        "weightUnit" to safeWeightUnit,
                        "imageBase64" to safeImage,
                        "imageDriveUrl" to safeDriveUrl,
                        "imageDriveFileId" to safeDriveFileId,
                        "customerId" to product.customerId.trim().take(128),
                        "customerName" to product.customerName.trim().take(140),
                        "unitLabel" to product.unitLabel.trim().ifBlank { "Cái" }.take(30),
                        "unitPrice" to safePrice,
                        "notes" to product.notes.trim().take(400),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProduct(workspaceOwnerId: String, productId: String): Result<Unit> {
        var docPath = "users/$workspaceOwnerId/products/$productId"
        return try {
            requireUserId()
            require(productId.isNotBlank()) { "Mã sản phẩm không hợp lệ." }
            val docRef = db.collection("users").document(workspaceOwnerId).collection("products").document(productId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveContract(workspaceOwnerId: String, contract: ContractRecord): Result<Unit> {
        var docPath = "users/$workspaceOwnerId/contracts"
        return try {
            requireUserId()
            val cleanNo = contract.contractNo.trim().uppercase().take(40)
            require(cleanNo.matches(Regex("^[a-zA-Z0-9_\\-\\./]+$"))) {
                "Số hợp đồng chỉ gồm chữ, số, dấu gạch ngang, gạch chéo hoặc dấu chấm (VD: HDMB-2026/001, HDLD-2026-01)."
            }
            val cleanTitle = contract.title.trim().take(180)
            require(cleanTitle.isNotEmpty()) { "Tên / nội dung hợp đồng không được để trống." }
            val cleanPartyName = contract.partyName.trim().take(140)
            require(cleanPartyName.isNotEmpty()) { "Tên đối tác hoặc người lao động không được để trống." }

            val category = contract.resolvedCategory()
            val direction = if (category == ContractCategory.LABOR) {
                SalesContractDirection.NONE
            } else {
                contract.resolvedSalesDirection()
            }
            val termType = contract.resolvedTermType()
            val status = contract.resolvedStatus()

            val cleanStart = contract.startDate.trim()
            require(cleanStart.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) {
                "Ngày bắt đầu hiệu lực phải đúng định dạng Năm-Tháng-Ngày (VD: 2026-01-15)."
            }
            val cleanEnd = if (termType == ContractTermType.INDEFINITE) "" else contract.endDate.trim()
            if (termType == ContractTermType.FIXED_TERM) {
                require(cleanEnd.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) {
                    "Hợp đồng có thời hạn cần nhập ngày hết hạn (YYYY-MM-DD)."
                }
                require(cleanEnd >= cleanStart) {
                    "Ngày hết hạn hợp đồng không được trước ngày bắt đầu hiệu lực."
                }
            }

            val safeValue = contract.contractValue.coerceIn(0L, 1_000_000_000_000_000L)
            val safeLeadDays = if (termType == ContractTermType.INDEFINITE) {
                0L
            } else {
                contract.reminderDaysBefore.coerceIn(0L, 365L)
            }

            val colRef = db.collection("users").document(workspaceOwnerId).collection("contracts")
            if (contract.id.isBlank()) {
                val docRef = colRef.document()
                docPath = docRef.path
                docRef.set(
                    mapOf(
                        "userId" to workspaceOwnerId,
                        "contractNo" to cleanNo,
                        "title" to cleanTitle,
                        "contractCategory" to category.name,
                        "salesDirection" to direction.name,
                        "termType" to termType.name,
                        "partyId" to contract.partyId.trim().take(128),
                        "partyName" to cleanPartyName,
                        "partyPhone" to contract.partyPhone.trim().take(30),
                        "startDate" to cleanStart,
                        "endDate" to cleanEnd,
                        "contractValue" to safeValue,
                        "reminderDaysBefore" to safeLeadDays,
                        "status" to status.name,
                        "notes" to contract.notes.trim().take(500),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val docRef = colRef.document(contract.id)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "contractNo" to cleanNo,
                        "title" to cleanTitle,
                        "contractCategory" to category.name,
                        "salesDirection" to direction.name,
                        "termType" to termType.name,
                        "partyId" to contract.partyId.trim().take(128),
                        "partyName" to cleanPartyName,
                        "partyPhone" to contract.partyPhone.trim().take(30),
                        "startDate" to cleanStart,
                        "endDate" to cleanEnd,
                        "contractValue" to safeValue,
                        "reminderDaysBefore" to safeLeadDays,
                        "status" to status.name,
                        "notes" to contract.notes.trim().take(500),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteContract(workspaceOwnerId: String, contractId: String): Result<Unit> {
        var docPath = "users/$workspaceOwnerId/contracts/$contractId"
        return try {
            requireUserId()
            require(contractId.isNotBlank()) { "Mã hợp đồng không hợp lệ." }
            val docRef = db.collection("users").document(workspaceOwnerId).collection("contracts").document(contractId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Warehouse: Customer Dispatch Orders & Circular 99 Goods Issue Slips (Issue-Only) ---

    suspend fun saveWarehouseOrder(
        workspaceOwnerId: String,
        order: WarehouseOrder
    ): Result<String> {
        var docPath = "users/$workspaceOwnerId/warehouseOrders"
        return try {
            requireUserId()
            val cleanNo = order.orderNo.trim().uppercase().take(40)
            require(cleanNo.matches(Regex("^[a-zA-Z0-9_\\-\\./]+$"))) {
                "Số đơn hàng chỉ gồm chữ, số, dấu gạch ngang, gạch chéo hoặc dấu chấm (VD: DH-2026-001)."
            }
            val cleanCustomerName = order.customerName.trim().take(140)
            require(cleanCustomerName.isNotEmpty()) {
                "Vui lòng chọn hoặc nhập tên khách hàng cho đơn hàng."
            }
            val cleanOrderDate = order.orderDate.trim()
            require(cleanOrderDate.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) {
                "Ngày lập đơn hàng phải đúng định dạng YYYY-MM-DD."
            }
            val cleanExpectedDate = order.expectedDeliveryDate.trim()
            if (cleanExpectedDate.isNotEmpty()) {
                require(cleanExpectedDate.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) {
                    "Ngày hẹn giao phải đúng định dạng YYYY-MM-DD hoặc để trống."
                }
            }
            val validLines = order.lines
                .filter { it.productName.isNotBlank() && it.orderedQty > 0.0 }
                .take(50)
                .mapIndexed { idx, line ->
                    line.copy(
                        lineId = line.lineId.trim().ifBlank { "ln_${idx + 1}_${System.currentTimeMillis() % 10000}" }
                    )
                }
            require(validLines.isNotEmpty()) {
                "Đơn hàng cần ít nhất 1 mặt hàng có số lượng đặt lớn hơn 0."
            }

            val status = order.resolvedStatus()
            val colRef = db.collection("users").document(workspaceOwnerId).collection("warehouseOrders")
            val isUpdate = order.id.isNotBlank()
            val docRef = if (isUpdate) colRef.document(order.id) else colRef.document()
            docPath = docRef.path

            val lineMaps = validLines.map(WarehouseOrderLine::toMap)
            if (isUpdate) {
                docRef.update(
                    mapOf(
                        "orderNo" to cleanNo,
                        "customerId" to order.customerId.trim().take(128),
                        "customerName" to cleanCustomerName,
                        "customerAddress" to order.customerAddress.trim().take(240),
                        "customerTaxCode" to order.customerTaxCode.trim().take(30),
                        "orderDate" to cleanOrderDate,
                        "expectedDeliveryDate" to cleanExpectedDate,
                        "status" to status.name,
                        "notes" to order.notes.trim().take(500),
                        "lines" to lineMaps,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to workspaceOwnerId,
                        "orderNo" to cleanNo,
                        "customerId" to order.customerId.trim().take(128),
                        "customerName" to cleanCustomerName,
                        "customerAddress" to order.customerAddress.trim().take(240),
                        "customerTaxCode" to order.customerTaxCode.trim().take(30),
                        "orderDate" to cleanOrderDate,
                        "expectedDeliveryDate" to cleanExpectedDate,
                        "status" to status.name,
                        "notes" to order.notes.trim().take(500),
                        "lines" to lineMaps,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteWarehouseOrder(workspaceOwnerId: String, orderId: String): Result<Unit> {
        var docPath = "users/$workspaceOwnerId/warehouseOrders/$orderId"
        return try {
            requireUserId()
            require(orderId.isNotBlank()) { "Mã đơn hàng không hợp lệ." }
            val docRef = db.collection("users").document(workspaceOwnerId)
                .collection("warehouseOrders").document(orderId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveWarehouseIssue(
        workspaceOwnerId: String,
        slip: WarehouseIssueSlip
    ): Result<String> {
        var docPath = "users/$workspaceOwnerId/warehouseIssues"
        return try {
            requireUserId()
            val cleanSlipNo = slip.slipNo.trim().uppercase().take(40)
            require(cleanSlipNo.matches(Regex("^[a-zA-Z0-9_\\-\\./]+$"))) {
                "Số phiếu xuất kho chỉ gồm chữ, số, dấu gạch ngang, gạch chéo hoặc dấu chấm (VD: PXK-2026-001)."
            }
            val cleanDate = slip.issueDate.trim()
            require(cleanDate.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) {
                "Ngày xuất kho phải đúng định dạng YYYY-MM-DD."
            }
            val cleanOrderId = slip.orderId.trim().take(128)
            val cleanOrderNo = slip.orderNo.trim().take(40)
            require(cleanOrderId.isNotEmpty() && cleanOrderNo.isNotEmpty()) {
                "Phiếu xuất kho phải gắn với một đơn hàng khách hàng đã tạo."
            }
            val cleanCustomerName = slip.customerName.trim().take(140)
            require(cleanCustomerName.isNotEmpty()) { "Tên khách hàng không được để trống." }
            val cleanReceiver = slip.receiverName.trim().ifBlank { cleanCustomerName }.take(120)
            val cleanReason = slip.reason.trim().ifBlank { "Xuất hàng theo đơn hàng $cleanOrderNo" }.take(240)
            val cleanWarehouse = slip.warehouseName.trim().ifBlank { "Kho thành phẩm" }.take(120)
            val cleanDebit = slip.debitAccount.trim().ifBlank { "632" }
                .filter { it.isLetterOrDigit() }.take(16).ifBlank { "632" }
            val cleanCredit = slip.creditAccount.trim().ifBlank { "155" }
                .filter { it.isLetterOrDigit() }.take(16).ifBlank { "155" }

            val validLines = slip.lines
                .filter { it.productName.isNotBlank() && it.actualQty > 0.0 }
                .take(50)
                .map { line ->
                    val safeReq = if (line.requestedQty > 0.0) line.requestedQty else line.actualQty
                    val safeAmt = kotlin.math.round(line.actualQty * line.unitPrice.toDouble()).toLong().coerceAtLeast(0L)
                    line.copy(requestedQty = safeReq, amount = safeAmt)
                }
            require(validLines.isNotEmpty()) {
                "Phiếu xuất kho cần ít nhất 1 mặt hàng có số lượng thực xuất lớn hơn 0."
            }
            val totalAmount = validLines.sumOf { it.amount }.coerceIn(0L, 1_000_000_000_000_000L)
            val lineMaps = validLines.map(WarehouseIssueLine::toMap)

            val colRef = db.collection("users").document(workspaceOwnerId).collection("warehouseIssues")
            val isUpdate = slip.id.isNotBlank()
            val docRef = if (isUpdate) colRef.document(slip.id) else colRef.document()
            docPath = docRef.path

            if (isUpdate) {
                docRef.update(
                    mapOf(
                        "slipNo" to cleanSlipNo,
                        "issueDate" to cleanDate,
                        "orderId" to cleanOrderId,
                        "orderNo" to cleanOrderNo,
                        "customerId" to slip.customerId.trim().take(128),
                        "customerName" to cleanCustomerName,
                        "customerAddress" to slip.customerAddress.trim().take(240),
                        "receiverName" to cleanReceiver,
                        "reason" to cleanReason,
                        "warehouseName" to cleanWarehouse,
                        "warehouseAddress" to slip.warehouseAddress.trim().take(240),
                        "debitAccount" to cleanDebit,
                        "creditAccount" to cleanCredit,
                        "attachedDocs" to slip.attachedDocs.trim().take(180),
                        "totalAmount" to totalAmount,
                        "lines" to lineMaps,
                        "notes" to slip.notes.trim().take(500),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to workspaceOwnerId,
                        "slipNo" to cleanSlipNo,
                        "issueDate" to cleanDate,
                        "orderId" to cleanOrderId,
                        "orderNo" to cleanOrderNo,
                        "customerId" to slip.customerId.trim().take(128),
                        "customerName" to cleanCustomerName,
                        "customerAddress" to slip.customerAddress.trim().take(240),
                        "receiverName" to cleanReceiver,
                        "reason" to cleanReason,
                        "warehouseName" to cleanWarehouse,
                        "warehouseAddress" to slip.warehouseAddress.trim().take(240),
                        "debitAccount" to cleanDebit,
                        "creditAccount" to cleanCredit,
                        "attachedDocs" to slip.attachedDocs.trim().take(180),
                        "totalAmount" to totalAmount,
                        "lines" to lineMaps,
                        "notes" to slip.notes.trim().take(500),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteWarehouseIssue(workspaceOwnerId: String, issueId: String): Result<Unit> {
        var docPath = "users/$workspaceOwnerId/warehouseIssues/$issueId"
        return try {
            requireUserId()
            require(issueId.isNotBlank()) { "Mã phiếu xuất kho không hợp lệ." }
            val docRef = db.collection("users").document(workspaceOwnerId)
                .collection("warehouseIssues").document(issueId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Gmail User Linking & Granular Role Management ---

    suspend fun inviteMemberByGmail(
        companyName: String,
        memberEmail: String,
        memberDisplayName: String,
        role: WorkspaceRole,
        permissions: WorkspacePermissions
    ): Result<Unit> {
        var docPath = "workspaceLinks"
        return try {
            val ownerId = requireUserId()
            val ownerEmail = requireVerifiedEmailLower()
            val cleanMemberEmail = memberEmail.trim().lowercase()
            require(cleanMemberEmail.matches(Regex("^[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}$"))) {
                "Địa chỉ Gmail không hợp lệ. Vui lòng nhập đúng định dạng (VD: ketoan@gmail.com)."
            }
            require(cleanMemberEmail != ownerEmail) {
                "Không thể tự liên kết với chính địa chỉ Gmail của bạn."
            }
            val effectiveRole = if (role in WorkspaceRole.assignableRoles) role else permissions.matchingPresetRole()

            val linkId = buildDeterministicLinkId(ownerId, cleanMemberEmail)
            docPath = "workspaceLinks/$linkId"
            val linksCol = db.collection("workspaceLinks")
            val ownedSnaps = linksCol.whereEqualTo("ownerId", ownerId).get().await()
            val matchingDocs = ownedSnaps.documents.filter { doc ->
                doc.id == linkId || doc.getString("memberEmail").equals(cleanMemberEmail, ignoreCase = true)
            }
            for (existingDoc in matchingDocs) {
                val existingLink = existingDoc.toObject(WorkspaceLink::class.java)
                if (existingLink?.resolvedStatus() == LinkStatus.ACTIVE) {
                    return Result.failure(
                        IllegalStateException("Tài khoản Gmail này đã được liên kết. Bạn có thể tùy chỉnh quyền trực tiếp trong danh sách.")
                    )
                }
                existingDoc.reference.delete().await()
            }

            val linkRef = linksCol.document(linkId)
            linkRef.set(
                mapOf(
                    "ownerId" to ownerId,
                    "ownerEmail" to ownerEmail,
                    "companyName" to companyName.trim().ifBlank { "Công Ty TNHH Dịch Vụ Phát Triển Cơ Khí Bảo Tiến" }.take(120),
                    "memberEmail" to cleanMemberEmail,
                    "memberUid" to "",
                    "memberDisplayName" to memberDisplayName.trim().take(120),
                    "role" to effectiveRole.name,
                    "permissions" to permissions.toMap(),
                    "status" to LinkStatus.PENDING.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateLinkedMemberPermissions(
        link: WorkspaceLink,
        newRole: WorkspaceRole,
        newPermissions: WorkspacePermissions
    ): Result<Unit> {
        val docPath = "workspaceLinks/${link.id}"
        return try {
            val ownerId = requireUserId()
            require(link.ownerId == ownerId) { "Chỉ chủ sở hữu mới có quyền thay đổi phân quyền thành viên." }
            val effectiveRole = if (newRole in WorkspaceRole.assignableRoles) newRole else newPermissions.matchingPresetRole()

            val batch = db.batch()
            val linkRef = db.collection("workspaceLinks").document(link.id)
            batch.update(
                linkRef,
                mapOf(
                    "role" to effectiveRole.name,
                    "permissions" to newPermissions.toMap(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (link.memberUid.isNotBlank() && link.resolvedStatus() == LinkStatus.ACTIVE) {
                val memberRef = db.collection("users").document(ownerId)
                    .collection("members").document(link.memberUid)
                batch.update(
                    memberRef,
                    mapOf(
                        "role" to effectiveRole.name,
                        "permissions" to newPermissions.toMap(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun revokeLinkedMember(link: WorkspaceLink): Result<Unit> {
        val docPath = "workspaceLinks/${link.id}"
        return try {
            val ownerId = requireUserId()
            require(link.ownerId == ownerId) { "Chỉ chủ sở hữu mới có quyền thu hồi liên kết." }

            val batch = db.batch()
            batch.delete(db.collection("workspaceLinks").document(link.id))
            if (link.memberUid.isNotBlank()) {
                val memberRef = db.collection("users").document(ownerId)
                    .collection("members").document(link.memberUid)
                batch.delete(memberRef)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun acceptWorkspaceInvitation(link: WorkspaceLink, displayName: String): Result<Unit> {
        val docPath = "workspaceLinks/${link.id}"
        return try {
            val uid = requireUserId()
            val emailLower = requireVerifiedEmailLower()
            require(link.memberEmail.equals(emailLower, ignoreCase = true)) {
                "Lời mời này không dành cho tài khoản Gmail hiện tại."
            }
            require(link.resolvedStatus() == LinkStatus.PENDING) {
                "Lời mời liên kết này đã được xử lý hoặc không còn hiệu lực."
            }

            val cleanDisplay = displayName.trim().ifBlank { link.memberDisplayName }.take(120)
            val resolvedPerms = link.resolvedPermissions()
            val batch = db.batch()
            val linkRef = db.collection("workspaceLinks").document(link.id)
            batch.update(
                linkRef,
                mapOf(
                    "memberUid" to uid,
                    "memberDisplayName" to cleanDisplay,
                    "status" to LinkStatus.ACTIVE.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val memberRef = db.collection("users").document(link.ownerId)
                .collection("members").document(uid)
            batch.set(
                memberRef,
                mapOf(
                    "ownerId" to link.ownerId,
                    "memberUid" to uid,
                    "memberEmail" to emailLower,
                    "linkId" to link.id,
                    "role" to link.role,
                    "permissions" to resolvedPerms.toMap(),
                    "status" to LinkStatus.ACTIVE.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun declineOrLeaveWorkspace(link: WorkspaceLink): Result<Unit> {
        val docPath = "workspaceLinks/${link.id}"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            val linkRef = db.collection("workspaceLinks").document(link.id)
            batch.update(
                linkRef,
                mapOf(
                    "status" to LinkStatus.REVOKED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (link.resolvedStatus() == LinkStatus.ACTIVE) {
                val memberRef = db.collection("users").document(link.ownerId)
                    .collection("members").document(uid)
                batch.delete(memberRef)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun loadSamplePeriodData(fiscalYear: Long): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            val userRef = db.collection("users").document(uid)
            val batch = db.batch()

            Circular99ChartOfAccounts.sampleOpeningBalances.forEach { (code, pair) ->
                val accRef = userRef.collection("accounts").document(code)
                batch.update(
                    accRef,
                    mapOf(
                        "openingDebit" to pair.first,
                        "openingCredit" to pair.second,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            Circular99ChartOfAccounts.samplePartners.forEach { p ->
                val pRef = userRef.collection("partners").document("sample_${p.partnerCode}")
                batch.set(
                    pRef,
                    mapOf(
                        "userId" to uid,
                        "partnerCode" to p.partnerCode,
                        "name" to p.name,
                        "partnerType" to p.partnerType,
                        "taxCode" to p.taxCode,
                        "phone" to p.phone,
                        "address" to p.address,
                        "defaultAccount" to p.defaultAccount,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            Circular99ChartOfAccounts.buildSampleVouchers(fiscalYear).forEach { v ->
                val vRef = userRef.collection("vouchers").document()
                batch.set(
                    vRef,
                    mapOf(
                        "userId" to uid,
                        "voucherNo" to v.voucherNo,
                        "voucherType" to v.voucherType,
                        "voucherDate" to v.voucherDate,
                        "description" to v.description,
                        "partnerName" to v.partnerName,
                        "referenceNo" to v.referenceNo,
                        "cashFlowCode" to v.cashFlowCode,
                        "status" to v.status,
                        "totalAmount" to v.totalAmount,
                        "lines" to v.lines.map(JournalLine::toMap),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- Employees, Social Insurance (BHXH) & Monthly Attendance ---

    suspend fun saveEmployee(workspaceOwnerId: String, employee: EmployeeRecord): Result<String> {
        var docPath = "users/$workspaceOwnerId/employees"
        return try {
            requireUserId()
            val cleanCode = employee.employeeCode.trim()
                .filter { it.isLetterOrDigit() || it == '_' || it == '-' }
                .uppercase()
                .take(24)
            require(cleanCode.isNotEmpty()) { "Mã nhân viên không được để trống." }
            val cleanName = employee.fullName.trim().take(120)
            require(cleanName.isNotEmpty()) { "Họ tên nhân viên không được để trống." }

            val col = db.collection("users").document(workspaceOwnerId).collection("employees")
            val isUpdate = employee.id.isNotBlank()
            val docRef = if (isUpdate) col.document(employee.id) else col.document()
            docPath = "users/$workspaceOwnerId/employees/${docRef.id}"

            val dept = employee.resolvedDepartment()
            val expAcc = employee.resolvedExpenseAccount()

            if (isUpdate) {
                docRef.update(
                    mapOf(
                        "employeeCode" to cleanCode,
                        "fullName" to cleanName,
                        "position" to employee.position.trim().take(80),
                        "department" to dept.name,
                        "expenseAccount" to expAcc,
                        "socialInsuranceNo" to employee.socialInsuranceNo.trim().take(30),
                        "taxCode" to employee.taxCode.trim().take(30),
                        "dependentsCount" to employee.dependentsCount.coerceIn(0L, 20L),
                        "baseSalary" to employee.baseSalary.coerceAtLeast(0L),
                        "insuranceSalary" to employee.insuranceSalary.coerceAtLeast(0L),
                        "allowance" to employee.allowance.coerceAtLeast(0L),
                        "overtimeHourlyRate" to employee.overtimeHourlyRate.coerceIn(0L, 100_000_000L),
                        "participatesInsurance" to employee.participatesInsurance,
                        "participatesUnionFee" to employee.participatesUnionFee,
                        "insuranceContributionMode" to employee.resolvedInsuranceMode().name,
                        "active" to employee.active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to workspaceOwnerId,
                        "employeeCode" to cleanCode,
                        "fullName" to cleanName,
                        "position" to employee.position.trim().take(80),
                        "department" to dept.name,
                        "expenseAccount" to expAcc,
                        "socialInsuranceNo" to employee.socialInsuranceNo.trim().take(30),
                        "taxCode" to employee.taxCode.trim().take(30),
                        "dependentsCount" to employee.dependentsCount.coerceIn(0L, 20L),
                        "baseSalary" to employee.baseSalary.coerceAtLeast(0L),
                        "insuranceSalary" to employee.insuranceSalary.coerceAtLeast(0L),
                        "allowance" to employee.allowance.coerceAtLeast(0L),
                        "overtimeHourlyRate" to employee.overtimeHourlyRate.coerceIn(0L, 100_000_000L),
                        "participatesInsurance" to employee.participatesInsurance,
                        "participatesUnionFee" to employee.participatesUnionFee,
                        "insuranceContributionMode" to employee.resolvedInsuranceMode().name,
                        "active" to employee.active,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteEmployee(workspaceOwnerId: String, employeeId: String): Result<Unit> {
        val docPath = "users/$workspaceOwnerId/employees/$employeeId"
        return try {
            requireUserId()
            db.collection("users").document(workspaceOwnerId)
                .collection("employees").document(employeeId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveAttendance(workspaceOwnerId: String, record: AttendanceRecord): Result<Unit> {
        val docId = PayrollEngine.attendanceDocId(record.employeeId, record.year, record.month.toInt())
        val docPath = "users/$workspaceOwnerId/attendance/$docId"
        return try {
            requireUserId()
            val docRef = db.collection("users").document(workspaceOwnerId)
                .collection("attendance").document(docId)
            val snap = docRef.get().await()
            val stdDays = record.standardWorkDays.coerceIn(1.0, 31.0)
            val worked = record.workedDays.coerceIn(0.0, 31.0)
            val paidLeave = record.paidLeaveDays.coerceIn(0.0, 31.0)
            val unpaidLeave = record.unpaidLeaveDays.coerceIn(0.0, 31.0)
            val otW = record.overtimeHoursWeekday.coerceIn(0.0, 300.0)
            val otWe = record.overtimeHoursWeekend.coerceIn(0.0, 300.0)
            val otH = record.overtimeHoursHoliday.coerceIn(0.0, 300.0)
            val agreedOtRate = record.agreedOvertimeHourlyRate.coerceIn(0L, 100_000_000L)
            val maxDay = PayrollEngine.daysInMonth(record.year, record.month.toInt())
            val cleanDailyMarks = buildMap<String, String> {
                record.dailyMarks.forEach { (k, v) ->
                    val d = k.toIntOrNull()
                    val code = DailyAttendanceCode.fromCode(v)
                    if (d != null && d in 1..maxDay && code != null) {
                        put(d.toString(), code.name)
                    }
                }
            }
            val cleanDailyOt = buildMap<String, Double> {
                record.dailyOvertimeHours.forEach { (k, v) ->
                    val d = k.toIntOrNull()
                    val safeH = v.coerceIn(0.0, 16.0)
                    if (d != null && d in 1..maxDay && safeH > 0.0) {
                        put(d.toString(), safeH)
                    }
                }
            }

            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "standardWorkDays" to stdDays,
                        "workedDays" to worked,
                        "paidLeaveDays" to paidLeave,
                        "unpaidLeaveDays" to unpaidLeave,
                        "overtimeHoursWeekday" to otW,
                        "overtimeHoursWeekend" to otWe,
                        "overtimeHoursHoliday" to otH,
                        "agreedOvertimeHourlyRate" to agreedOtRate,
                        "bonus" to record.bonus.coerceAtLeast(0L),
                        "advanceOrDeduction" to record.advanceOrDeduction.coerceAtLeast(0L),
                        "note" to record.note.trim().take(200),
                        "dailyMarks" to cleanDailyMarks,
                        "dailyOvertimeHours" to cleanDailyOt,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to workspaceOwnerId,
                        "employeeId" to record.employeeId,
                        "year" to record.year.coerceIn(2020L, 2100L),
                        "month" to record.month.coerceIn(1L, 12L),
                        "standardWorkDays" to stdDays,
                        "workedDays" to worked,
                        "paidLeaveDays" to paidLeave,
                        "unpaidLeaveDays" to unpaidLeave,
                        "overtimeHoursWeekday" to otW,
                        "overtimeHoursWeekend" to otWe,
                        "overtimeHoursHoliday" to otH,
                        "agreedOvertimeHourlyRate" to agreedOtRate,
                        "bonus" to record.bonus.coerceAtLeast(0L),
                        "advanceOrDeduction" to record.advanceOrDeduction.coerceAtLeast(0L),
                        "note" to record.note.trim().take(200),
                        "dailyMarks" to cleanDailyMarks,
                        "dailyOvertimeHours" to cleanDailyOt,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markFullAttendanceForMonth(
        workspaceOwnerId: String,
        employees: List<EmployeeRecord>,
        existingAttendanceIds: Set<String>,
        year: Long,
        month: Int,
        standardWorkDays: Double = 26.0
    ): Result<Unit> {
        val docPath = "users/$workspaceOwnerId/attendance"
        return try {
            requireUserId()
            val col = db.collection("users").document(workspaceOwnerId).collection("attendance")
            val batch = db.batch()
            val defaultDailyMarks = PayrollEngine.buildDefaultDailyMarks(year, month)
            val calendarWorkDays = defaultDailyMarks.values
                .count { it == DailyAttendanceCode.X.name }
                .toDouble()
                .coerceIn(1.0, 31.0)
            val effectiveStandard = if (standardWorkDays > 0.0) calendarWorkDays else 26.0

            employees.filter { it.active }.forEach { emp ->
                val docId = PayrollEngine.attendanceDocId(emp.id, year, month)
                val ref = col.document(docId)
                if (docId in existingAttendanceIds) {
                    batch.update(
                        ref,
                        mapOf(
                            "standardWorkDays" to effectiveStandard,
                            "workedDays" to calendarWorkDays,
                            "paidLeaveDays" to 0.0,
                            "unpaidLeaveDays" to 0.0,
                            "dailyMarks" to defaultDailyMarks,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    batch.set(
                        ref,
                        mapOf(
                            "userId" to workspaceOwnerId,
                            "employeeId" to emp.id,
                            "year" to year,
                            "month" to month.toLong(),
                            "standardWorkDays" to effectiveStandard,
                            "workedDays" to calendarWorkDays,
                            "paidLeaveDays" to 0.0,
                            "unpaidLeaveDays" to 0.0,
                            "overtimeHoursWeekday" to 0.0,
                            "overtimeHoursWeekend" to 0.0,
                            "overtimeHoursHoliday" to 0.0,
                            "agreedOvertimeHourlyRate" to 0L,
                            "bonus" to 0L,
                            "advanceOrDeduction" to 0L,
                            "note" to "Chấm đủ công tháng $month/$year",
                            "dailyMarks" to defaultDailyMarks,
                            "dailyOvertimeHours" to emptyMap<String, Double>(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markDayForAllEmployees(
        workspaceOwnerId: String,
        employees: List<EmployeeRecord>,
        existingAttendanceByEmp: Map<String, AttendanceRecord>,
        year: Long,
        month: Int,
        day: Int,
        code: DailyAttendanceCode
    ): Result<Unit> {
        val docPath = "users/$workspaceOwnerId/attendance"
        return try {
            requireUserId()
            val col = db.collection("users").document(workspaceOwnerId).collection("attendance")
            val batch = db.batch()
            employees.filter { it.active }.forEach { emp ->
                val docId = PayrollEngine.attendanceDocId(emp.id, year, month)
                val existing = existingAttendanceByEmp[emp.id]
                val baseRecord = existing ?: PayrollEngine.defaultAttendance(emp.id, year, month)
                val updated = PayrollEngine.applyDailyCellChange(baseRecord, day, code)
                val ref = col.document(docId)
                if (existing != null) {
                    batch.update(
                        ref,
                        mapOf(
                            "workedDays" to updated.workedDays,
                            "paidLeaveDays" to updated.paidLeaveDays,
                            "unpaidLeaveDays" to updated.unpaidLeaveDays,
                            "overtimeHoursWeekday" to updated.overtimeHoursWeekday,
                            "overtimeHoursWeekend" to updated.overtimeHoursWeekend,
                            "overtimeHoursHoliday" to updated.overtimeHoursHoliday,
                            "dailyMarks" to updated.dailyMarks,
                            "dailyOvertimeHours" to updated.dailyOvertimeHours,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    batch.set(
                        ref,
                        mapOf(
                            "userId" to workspaceOwnerId,
                            "employeeId" to emp.id,
                            "year" to year.coerceIn(2020L, 2100L),
                            "month" to month.toLong().coerceIn(1L, 12L),
                            "standardWorkDays" to updated.standardWorkDays.coerceIn(1.0, 31.0),
                            "workedDays" to updated.workedDays,
                            "paidLeaveDays" to updated.paidLeaveDays,
                            "unpaidLeaveDays" to updated.unpaidLeaveDays,
                            "overtimeHoursWeekday" to updated.overtimeHoursWeekday,
                            "overtimeHoursWeekend" to updated.overtimeHoursWeekend,
                            "overtimeHoursHoliday" to updated.overtimeHoursHoliday,
                            "agreedOvertimeHourlyRate" to updated.agreedOvertimeHourlyRate.coerceIn(0L, 100_000_000L),
                            "bonus" to updated.bonus.coerceAtLeast(0L),
                            "advanceOrDeduction" to updated.advanceOrDeduction.coerceAtLeast(0L),
                            "note" to updated.note.trim().take(200),
                            "dailyMarks" to updated.dailyMarks,
                            "dailyOvertimeHours" to updated.dailyOvertimeHours,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun loadSampleEmployees(workspaceOwnerId: String): Result<Unit> {
        val docPath = "users/$workspaceOwnerId/employees"
        return try {
            requireUserId()
            val col = db.collection("users").document(workspaceOwnerId).collection("employees")
            val batch = db.batch()
            PayrollEngine.sampleEmployees.forEach { emp ->
                val ref = col.document("sample_${emp.employeeCode}")
                batch.set(
                    ref,
                    mapOf(
                        "userId" to workspaceOwnerId,
                        "employeeCode" to emp.employeeCode,
                        "fullName" to emp.fullName,
                        "position" to emp.position,
                        "department" to emp.department,
                        "expenseAccount" to emp.expenseAccount,
                        "socialInsuranceNo" to emp.socialInsuranceNo,
                        "taxCode" to emp.taxCode,
                        "dependentsCount" to emp.dependentsCount,
                        "baseSalary" to emp.baseSalary,
                        "insuranceSalary" to emp.insuranceSalary,
                        "allowance" to emp.allowance,
                        "overtimeHourlyRate" to emp.overtimeHourlyRate.coerceIn(0L, 100_000_000L),
                        "participatesInsurance" to emp.participatesInsurance,
                        "participatesUnionFee" to emp.participatesUnionFee,
                        "insuranceContributionMode" to emp.resolvedInsuranceMode().name,
                        "active" to emp.active,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateAllEmployeesInsuranceMode(
        workspaceOwnerId: String,
        employees: List<EmployeeRecord>,
        mode: InsuranceContributionMode
    ): Result<Unit> {
        val docPath = "users/$workspaceOwnerId/employees"
        return try {
            requireUserId()
            val col = db.collection("users").document(workspaceOwnerId).collection("employees")
            val batch = db.batch()
            employees.forEach { emp ->
                if (emp.id.isNotBlank()) {
                    batch.update(
                        col.document(emp.id),
                        mapOf(
                            "insuranceContributionMode" to mode.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }
}
