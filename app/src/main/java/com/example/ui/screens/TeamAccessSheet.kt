package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.LinkStatus
import com.example.data.model.WorkspaceLink
import com.example.data.model.WorkspacePermissions
import com.example.data.model.WorkspaceRole
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.viewmodel.AccountingDashboardModel
import com.example.ui.viewmodel.TeamActionFeedback

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamAccessSheet(
    data: AccountingDashboardModel,
    ownUserId: String,
    isMutating: Boolean,
    feedback: TeamActionFeedback?,
    onClearFeedback: () -> Unit,
    onDismiss: () -> Unit,
    onInviteByGmail: (
        email: String,
        displayName: String,
        role: WorkspaceRole,
        permissions: WorkspacePermissions,
        onDone: () -> Unit
    ) -> Unit,
    onUpdatePermissions: (WorkspaceLink, WorkspaceRole, WorkspacePermissions) -> Unit,
    onRevokeMember: (WorkspaceLink) -> Unit,
    onAcceptInvitation: (WorkspaceLink) -> Unit,
    onDeclineOrLeave: (WorkspaceLink) -> Unit,
    onSwitchWorkspace: (ownerId: String, companyLabel: String?) -> Unit,
    onSetDefaultWorkspace: (ownerId: String, companyLabel: String?) -> Unit = { _, _ -> }
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val finColors = LocalFinancialColors.current

    var selectedTab by remember {
        mutableIntStateOf(if (data.pendingInviteCount > 0) 1 else 0)
    }

    var inviteEmail by remember { mutableStateOf("") }
    var inviteName by remember { mutableStateOf("") }
    var invitePermissions by remember { mutableStateOf(WorkspacePermissions.ACCOUNTANT_DEFAULTS) }
    var inviteValidationError by remember { mutableStateOf<String?>(null) }

    var roleEditTarget by remember { mutableStateOf<WorkspaceLink?>(null) }
    var revokeTarget by remember { mutableStateOf<WorkspaceLink?>(null) }
    var leaveTarget by remember { mutableStateOf<WorkspaceLink?>(null) }

    val pendingIncoming = remember(data.incomingLinks) {
        data.incomingLinks.filter { it.resolvedStatus() == LinkStatus.PENDING }
    }
    val activeIncoming = remember(data.incomingLinks) {
        data.incomingLinks.filter { it.resolvedStatus() == LinkStatus.ACTIVE }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .navigationBarsPadding()
        ) {
            // Sheet Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Liên kết Gmail & Phân quyền",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Tài khoản: ${data.currentUserEmail.ifBlank { "Đã đăng nhập Google" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_team_access_sheet")) {
                    Icon(Icons.Filled.Close, contentDescription = "Đóng")
                }
            }

            // Tab Switcher
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                SegmentedButton(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    icon = { Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("team_tab_permissions")
                ) {
                    Text("Phân quyền (${data.ownedLinks.size})")
                }
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    icon = { Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("team_tab_workspaces")
                ) {
                    val badge = if (data.pendingInviteCount > 0) " (${data.pendingInviteCount})" else ""
                    Text("Sổ liên kết$badge")
                }
            }

            if (feedback != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (feedback.isError) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("team_feedback_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = feedback.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (feedback.isError) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onClearFeedback, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Đóng thông báo",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (selectedTab == 0) {
                    // Current Role & Effective Permissions Summary
                    CurrentRolePermissionsCard(
                        companyName = data.profile.companyName,
                        isOwnWorkspace = data.isOwnWorkspace,
                        role = data.currentRole,
                        permissions = data.currentPermissions
                    )

                    if (!data.isOwnWorkspace) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = finColors.goldSurface,
                            border = BorderStroke(1.dp, finColors.goldAccent.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Đang làm việc trên sổ được chia sẻ",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = "Chỉ Chủ sở hữu mới có thể mời thêm Gmail hoặc thay đổi phân quyền. Chuyển về sổ của bạn để quản lý nhóm kế toán riêng.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                )
                                OutlinedButton(
                                    onClick = {
                                        onSwitchWorkspace(ownUserId, null)
                                        onDismiss()
                                    },
                                    modifier = Modifier.testTag("return_own_workspace_btn")
                                ) {
                                    Text("Chuyển về sổ của tôi")
                                }
                            }
                        }
                    } else {
                        // Owner Invite by Gmail Form
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, finColors.subtleBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.GroupAdd,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Liên kết người dùng mới qua Gmail",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }

                                OutlinedTextField(
                                    value = inviteEmail,
                                    onValueChange = {
                                        inviteEmail = it
                                        inviteValidationError = null
                                    },
                                    label = { Text("Địa chỉ Gmail thành viên *") },
                                    placeholder = { Text("ketoan@gmail.com") },
                                    leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("invite_gmail_input")
                                )

                                OutlinedTextField(
                                    value = inviteName,
                                    onValueChange = { inviteName = it },
                                    label = { Text("Tên hiển thị / Chức danh (tùy chọn)") },
                                    placeholder = { Text("VD: Nguyễn Văn A - Kế toán tổng hợp") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("invite_name_input")
                                )

                                CustomPermissionsEditor(
                                    permissions = invitePermissions,
                                    onChange = { invitePermissions = it }
                                )

                                if (inviteValidationError != null) {
                                    Text(
                                        text = inviteValidationError ?: "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }

                                Button(
                                    enabled = !isMutating,
                                    onClick = {
                                        val clean = inviteEmail.trim().lowercase()
                                        if (!clean.matches(Regex("^[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}$"))) {
                                            inviteValidationError =
                                                "Vui lòng nhập địa chỉ Gmail hợp lệ (VD: ketoan@gmail.com)."
                                            return@Button
                                        }
                                        if (clean == data.currentUserEmail.trim().lowercase()) {
                                            inviteValidationError =
                                                "Không thể tự liên kết với chính Gmail của bạn."
                                            return@Button
                                        }
                                        val resolvedRole = invitePermissions.matchingPresetRole()
                                        onInviteByGmail(clean, inviteName.trim(), resolvedRole, invitePermissions) {
                                            inviteEmail = ""
                                            inviteName = ""
                                            inviteValidationError = null
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("send_gmail_invite_btn")
                                ) {
                                    if (isMutating) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Đang gửi liên kết...")
                                    } else {
                                        Text("Gửi liên kết Gmail")
                                    }
                                }
                            }
                        }

                        // Linked Members List
                        Text(
                            text = "Thành viên đã liên kết (${data.ownedLinks.size})",
                            style = MaterialTheme.typography.titleMedium
                        )

                        if (data.ownedLinks.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, finColors.subtleBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Groups,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        text = "Chưa có thành viên liên kết",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "Nhập địa chỉ Gmail của Kế toán trưởng, Kế toán viên hoặc người xem báo cáo ở phía trên để cấp quyền an toàn.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            data.ownedLinks.forEach { link ->
                                LinkedMemberRowCard(
                                    link = link,
                                    isMutating = isMutating,
                                    onEditRole = { roleEditTarget = link },
                                    onRevoke = { revokeTarget = link }
                                )
                            }
                        }
                    }
                } else {
                    // TAB 1: WORKSPACES & INCOMING INVITATIONS
                    Text(
                        text = "Sổ kế toán của bạn",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    val isOwnDefault = data.defaultWorkspaceOwnerId == ownUserId
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (data.isOwnWorkspace) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            1.dp,
                            if (data.isOwnWorkspace) MaterialTheme.colorScheme.primary else finColors.subtleBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Business,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = if (data.isOwnWorkspace) data.profile.companyName else "Sổ kế toán của tôi",
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (isOwnDefault) {
                                                DefaultWorkspaceBadge()
                                            }
                                        }
                                        Text(
                                            text = "Chủ sở hữu • ${data.currentUserEmail}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                if (data.isOwnWorkspace) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "Đang mở",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                } else {
                                    Button(
                                        onClick = {
                                            onSwitchWorkspace(ownUserId, null)
                                            onDismiss()
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("switch_own_workspace_btn")
                                    ) {
                                        Text("Mở sổ", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                            if (!isOwnDefault) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Start
                                ) {
                                    OutlinedButton(
                                        enabled = !isMutating,
                                        onClick = { onSetDefaultWorkspace(ownUserId, null) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("set_default_own_workspace_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.StarOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Đặt sổ của tôi làm mặc định", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }

                    if (pendingIncoming.isNotEmpty()) {
                        Text(
                            text = "Lời mời liên kết Gmail đang chờ (${pendingIncoming.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = finColors.goldAccent
                        )
                        pendingIncoming.forEach { link ->
                            PendingInvitationCard(
                                link = link,
                                isMutating = isMutating,
                                onAccept = { onAcceptInvitation(link) },
                                onDecline = { leaveTarget = link }
                            )
                        }
                    }

                    Text(
                        text = "Sổ kế toán được chia sẻ với bạn (${activeIncoming.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    if (activeIncoming.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, finColors.subtleBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Chưa có sổ kế toán nào được chia sẻ",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Khi Chủ sở hữu doanh nghiệp nhập địa chỉ Gmail (${data.currentUserEmail}) để cấp quyền, lời mời liên kết sẽ hiển thị ngay tại đây.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        activeIncoming.forEach { link ->
                            val isCurrentlyOpen = data.activeWorkspaceOwnerId == link.ownerId
                            val isDefaultWorkspace = data.defaultWorkspaceOwnerId == link.ownerId
                            SharedWorkspaceCard(
                                link = link,
                                isCurrentlyOpen = isCurrentlyOpen,
                                isDefaultWorkspace = isDefaultWorkspace,
                                isMutating = isMutating,
                                onOpen = {
                                    onSwitchWorkspace(link.ownerId, link.companyName)
                                    onDismiss()
                                },
                                onToggleDefault = {
                                    if (isDefaultWorkspace) {
                                        onSetDefaultWorkspace(ownUserId, null)
                                    } else {
                                        onSetDefaultWorkspace(link.ownerId, link.companyName)
                                    }
                                },
                                onLeave = { leaveTarget = link }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Edit Member Custom Permissions Dialog
    if (roleEditTarget != null) {
        val target = roleEditTarget!!
        var chosenPermissions by remember(target.id) { mutableStateOf(target.resolvedPermissions()) }
        AlertDialog(
            onDismissRequest = { roleEditTarget = null },
            title = {
                Column {
                    Text("Tùy chỉnh phân quyền thành viên")
                    Text(
                        text = target.memberEmail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CustomPermissionsEditor(
                        permissions = chosenPermissions,
                        onChange = { chosenPermissions = it }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val matchedRole = chosenPermissions.matchingPresetRole()
                        onUpdatePermissions(target, matchedRole, chosenPermissions)
                        roleEditTarget = null
                    },
                    modifier = Modifier.testTag("confirm_update_permissions_btn")
                ) {
                    Text("Lưu phân quyền")
                }
            },
            dismissButton = {
                TextButton(onClick = { roleEditTarget = null }) { Text("Hủy") }
            }
        )
    }

    // Revoke Member Confirmation Dialog
    if (revokeTarget != null) {
        val target = revokeTarget!!
        AlertDialog(
            onDismissRequest = { revokeTarget = null },
            title = { Text("Thu hồi liên kết Gmail?") },
            text = {
                Text(
                    "Tài khoản ${target.memberEmail} sẽ ngay lập tức bị thu hồi quyền truy cập vào sổ kế toán này."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRevokeMember(target)
                        revokeTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Thu hồi ngay")
                }
            },
            dismissButton = {
                TextButton(onClick = { revokeTarget = null }) { Text("Hủy") }
            }
        )
    }

    // Decline Invite / Leave Shared Workspace Confirmation Dialog
    if (leaveTarget != null) {
        val target = leaveTarget!!
        val isPending = target.resolvedStatus() == LinkStatus.PENDING
        AlertDialog(
            onDismissRequest = { leaveTarget = null },
            title = {
                Text(if (isPending) "Từ chối lời mời liên kết?" else "Rời khỏi sổ kế toán chia sẻ?")
            },
            text = {
                Text(
                    if (isPending) {
                        "Bạn có chắc muốn từ chối lời mời liên kết tới sổ ${target.companyName}?"
                    } else {
                        "Bạn sẽ không còn truy cập sổ kế toán ${target.companyName} trừ khi Chủ sở hữu gửi lại liên kết mới."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeclineOrLeave(target)
                        leaveTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(if (isPending) "Từ chối" else "Rời khỏi")
                }
            },
            dismissButton = {
                TextButton(onClick = { leaveTarget = null }) { Text("Hủy") }
            }
        )
    }
}

@Composable
private fun CustomPermissionsEditor(
    permissions: WorkspacePermissions,
    onChange: (WorkspacePermissions) -> Unit
) {
    val finColors = LocalFinancialColors.current
    val matchedRole = permissions.matchingPresetRole()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Mẫu nhanh hoặc bật/tắt từng quyền:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${permissions.enabledCount()}/7 quyền",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WorkspaceRole.presetRoles.forEach { preset ->
                FilterChip(
                    selected = matchedRole == preset,
                    onClick = { onChange(WorkspacePermissions.forRole(preset)) },
                    label = {
                        Text(
                            text = preset.labelVi,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    },
                    modifier = Modifier.testTag("role_chip_${preset.name.lowercase()}")
                )
            }
            FilterChip(
                selected = matchedRole == WorkspaceRole.CUSTOM,
                onClick = { },
                label = {
                    Text(
                        text = WorkspaceRole.CUSTOM.labelVi,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                },
                modifier = Modifier.testTag("role_chip_custom")
            )
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, finColors.subtleBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                PermissionSwitchRow(
                    title = "Lập & sửa chứng từ thường",
                    subtitle = "Phiếu thu/chi, Mua hàng, Bán hàng, Phiếu KT",
                    checked = permissions.canWriteVouchers,
                    testTag = "perm_switch_write_vouchers",
                    onCheckedChange = { onChange(permissions.copy(canWriteVouchers = it)) }
                )
                HorizontalDivider(color = finColors.subtleBorder.copy(alpha = 0.5f))
                PermissionSwitchRow(
                    title = "Xóa chứng từ kế toán",
                    subtitle = "Xóa chứng từ đã ghi sổ hoặc chứng từ nháp",
                    checked = permissions.canDeleteVouchers,
                    testTag = "perm_switch_delete_vouchers",
                    onCheckedChange = { onChange(permissions.copy(canDeleteVouchers = it)) }
                )
                HorizontalDivider(color = finColors.subtleBorder.copy(alpha = 0.5f))
                PermissionSwitchRow(
                    title = "Kết chuyển cuối kỳ 911",
                    subtitle = "Lập bút toán KC xác định KQKD & thuế TNDN",
                    checked = permissions.canClosePeriod,
                    testTag = "perm_switch_close_period",
                    onCheckedChange = { onChange(permissions.copy(canClosePeriod = it)) }
                )
                HorizontalDivider(color = finColors.subtleBorder.copy(alpha = 0.5f))
                PermissionSwitchRow(
                    title = "Quản lý Hệ thống TK & SDĐK",
                    subtitle = "Mở tiểu khoản TT99 và sửa số dư đầu kỳ",
                    checked = permissions.canManageAccounts,
                    testTag = "perm_switch_manage_accounts",
                    onCheckedChange = { onChange(permissions.copy(canManageAccounts = it)) }
                )
                HorizontalDivider(color = finColors.subtleBorder.copy(alpha = 0.5f))
                PermissionSwitchRow(
                    title = "Thêm & sửa đối tượng KH / NCC",
                    subtitle = "Cập nhật danh mục khách hàng, nhà cung cấp",
                    checked = permissions.canWritePartners,
                    testTag = "perm_switch_write_partners",
                    onCheckedChange = { onChange(permissions.copy(canWritePartners = it)) }
                )
                HorizontalDivider(color = finColors.subtleBorder.copy(alpha = 0.5f))
                PermissionSwitchRow(
                    title = "Xóa đối tượng KH / NCC",
                    subtitle = "Cho phép xóa khách hàng / nhà cung cấp",
                    checked = permissions.canDeletePartners,
                    testTag = "perm_switch_delete_partners",
                    onCheckedChange = { onChange(permissions.copy(canDeletePartners = it)) }
                )
                HorizontalDivider(color = finColors.subtleBorder.copy(alpha = 0.5f))
                PermissionSwitchRow(
                    title = "Kết xuất BCTC (Excel, PDF, XML)",
                    subtitle = "Lưu về máy và chia sẻ tệp B01, B02, B03, CĐPS",
                    checked = permissions.canExportReports,
                    testTag = "perm_switch_export_reports",
                    onCheckedChange = { onChange(permissions.copy(canExportReports = it)) }
                )
            }
        }
    }
}

@Composable
private fun PermissionSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun CurrentRolePermissionsCard(
    companyName: String,
    isOwnWorkspace: Boolean,
    role: WorkspaceRole,
    permissions: WorkspacePermissions
) {
    val finColors = LocalFinancialColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isOwnWorkspace) "Sổ hiện tại (Của bạn)" else "Sổ hiện tại (Liên kết)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = companyName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = role.labelVi,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = if (role == WorkspaceRole.OWNER) role.permissionsSummaryVi else permissions.summaryVi(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(color = finColors.subtleBorder.copy(alpha = 0.7f))

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PermissionRow("Xem sổ sách, Bảng CĐPS & BCTC", allowed = true)
                PermissionRow("Lập / sửa chứng từ thường", allowed = permissions.canWriteVouchers)
                PermissionRow("Xóa chứng từ kế toán", allowed = permissions.canDeleteVouchers)
                PermissionRow("Kết chuyển cuối kỳ 911 (KC)", allowed = permissions.canClosePeriod)
                PermissionRow("Mở tiểu khoản & sửa số dư đầu kỳ", allowed = permissions.canManageAccounts)
                PermissionRow("Thêm / sửa đối tượng KH & NCC", allowed = permissions.canWritePartners)
                PermissionRow("Xóa đối tượng KH & NCC", allowed = permissions.canDeletePartners)
                PermissionRow("Kết xuất BCTC sang Excel, PDF, XML", allowed = permissions.canExportReports)
                PermissionRow("Sửa thông tin DN & phân quyền Gmail", allowed = role.canManageMembers)
            }
        }
    }
}

@Composable
private fun PermissionRow(label: String, allowed: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = if (allowed) Icons.Filled.CheckCircle else Icons.Filled.Block,
            contentDescription = null,
            tint = if (allowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (allowed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        )
    }
}

@Composable
private fun LinkedMemberRowCard(
    link: WorkspaceLink,
    isMutating: Boolean,
    onEditRole: () -> Unit,
    onRevoke: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val status = link.resolvedStatus()
    val role = link.resolvedRole()

    val statusBg = when (status) {
        LinkStatus.ACTIVE -> MaterialTheme.colorScheme.primaryContainer
        LinkStatus.PENDING -> finColors.goldSurface
        LinkStatus.REVOKED -> MaterialTheme.colorScheme.errorContainer
    }
    val statusFg = when (status) {
        LinkStatus.ACTIVE -> MaterialTheme.colorScheme.onPrimaryContainer
        LinkStatus.PENDING -> MaterialTheme.colorScheme.onSecondaryContainer
        LinkStatus.REVOKED -> MaterialTheme.colorScheme.onErrorContainer
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, finColors.subtleBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (link.memberDisplayName.isNotBlank()) {
                        Text(
                            text = link.memberDisplayName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = link.memberEmail,
                        style = if (link.memberDisplayName.isBlank()) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
                        color = if (link.memberDisplayName.isBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(color = statusBg, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = status.labelVi,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusFg,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = link.resolvedPermissions().summaryVi(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "${role.labelVi} (${link.resolvedPermissions().enabledCount()}/7)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (status != LinkStatus.REVOKED) {
                        OutlinedButton(
                            enabled = !isMutating,
                            onClick = onEditRole,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Tùy chỉnh", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    TextButton(
                        enabled = !isMutating,
                        onClick = onRevoke,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PersonRemove,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (status == LinkStatus.REVOKED) "Xóa" else "Thu hồi",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingInvitationCard(
    link: WorkspaceLink,
    isMutating: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val role = link.resolvedRole()
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = finColors.goldSurface,
        border = BorderStroke(1.dp, finColors.goldAccent.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = link.companyName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                text = "Chủ sở hữu: ${link.ownerEmail}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
            )
            Text(
                text = "Quyền được cấp (${role.labelVi}): ${link.resolvedPermissions().summaryVi()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !isMutating,
                    onClick = onAccept,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("accept_invite_btn")
                ) {
                    Text("Chấp nhận liên kết")
                }
                OutlinedButton(
                    enabled = !isMutating,
                    onClick = onDecline,
                    modifier = Modifier.testTag("decline_invite_btn")
                ) {
                    Text("Từ chối")
                }
            }
        }
    }
}

@Composable
private fun DefaultWorkspaceBadge() {
    val finColors = LocalFinancialColors.current
    Surface(
        color = finColors.goldSurface,
        shape = RoundedCornerShape(6.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = "Sổ mặc định",
                tint = finColors.goldAccent,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = "Mặc định",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun SharedWorkspaceCard(
    link: WorkspaceLink,
    isCurrentlyOpen: Boolean,
    isDefaultWorkspace: Boolean,
    isMutating: Boolean,
    onOpen: () -> Unit,
    onToggleDefault: () -> Unit,
    onLeave: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val role = link.resolvedRole()
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isCurrentlyOpen) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            1.dp,
            if (isCurrentlyOpen) MaterialTheme.colorScheme.primary else finColors.subtleBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = link.companyName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isDefaultWorkspace) {
                            DefaultWorkspaceBadge()
                        }
                    }
                    Text(
                        text = "Chủ sở hữu: ${link.ownerEmail}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = role.labelVi,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Text(
                text = link.resolvedPermissions().summaryVi(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isCurrentlyOpen) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Đang mở",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    } else {
                        Button(
                            enabled = !isMutating,
                            onClick = onOpen,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("open_shared_workspace_${link.ownerId}")
                        ) {
                            Text("Mở sổ", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    OutlinedButton(
                        enabled = !isMutating,
                        onClick = onToggleDefault,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("toggle_default_workspace_${link.ownerId}")
                    ) {
                        Icon(
                            imageVector = if (isDefaultWorkspace) Icons.Filled.Star else Icons.Filled.StarOutline,
                            contentDescription = null,
                            tint = if (isDefaultWorkspace) finColors.goldAccent else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isDefaultWorkspace) "Bỏ mặc định" else "Đặt mặc định",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                TextButton(
                    enabled = !isMutating,
                    onClick = onLeave
                ) {
                    Text(
                        text = "Rời khỏi",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}
