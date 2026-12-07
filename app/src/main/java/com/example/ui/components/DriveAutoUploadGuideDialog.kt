package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.drive.DriveBridgePreferencesStore
import com.example.data.drive.GoogleDriveImageService
import com.example.data.drive.ResolvedDriveBridgeConfig
import kotlinx.coroutines.launch

/**
 * Lets authorized users reconfigure `DRIVE_UPLOAD_BRIDGE_URL` and `DRIVE_UPLOAD_TOKEN`
 * (persisted privately in Jetpack DataStore, with fallback to AI Studio Secrets / BuildConfig),
 * verify the live Apps Script connection, and copy the Google Apps Script bound to the default
 * Google Drive product folder (`1LCxcD3FWbGZayvWXm-KUwUaT0w1EM71N`).
 */
@Composable
fun DriveAutoUploadGuideDialog(
    bridgeConfig: ResolvedDriveBridgeConfig,
    canEditConfig: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val scriptSnippet = remember { GoogleDriveImageService.buildAutoUploadAppsScriptSnippet() }
    val manifestSnippet = remember { GoogleDriveImageService.buildAutoUploadAppsScriptManifestJson() }

    var bridgeUrlInput by remember(bridgeConfig.bridgeUrl, bridgeConfig.isCustomOverride) {
        mutableStateOf(bridgeConfig.bridgeUrl)
    }
    var uploadTokenInput by remember(bridgeConfig.uploadToken, bridgeConfig.isCustomOverride) {
        mutableStateOf(bridgeConfig.uploadToken)
    }
    var showTokenText by remember { mutableStateOf(false) }
    var selectedCodeTab by remember { mutableStateOf(0) } // 0 = Code.gs, 1 = appsscript.json
    var copiedScript by remember { mutableStateOf(false) }
    var copiedManifest by remember { mutableStateOf(false) }
    var isSavingConfig by remember { mutableStateOf(false) }
    var isTestingBridge by remember { mutableStateOf(false) }
    var statusSuccessMessage by remember { mutableStateOf<String?>(null) }
    var statusErrorMessage by remember { mutableStateOf<String?>(null) }

    val isBridgeActive = bridgeConfig.isBridgeConfigured

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isBridgeActive) Icons.Filled.CloudDone else Icons.Filled.CloudUpload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Cấu hình Auto Upload Drive",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isBridgeActive) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = when {
                                isBridgeActive && bridgeConfig.isCustomOverride ->
                                    "Trạng thái: Đã bật (dùng cấu hình đã lưu trong ứng dụng)"
                                isBridgeActive ->
                                    "Trạng thái: Đã bật (dùng giá trị từ AI Studio Secrets)"
                                else ->
                                    "Trạng thái: Chưa cấu hình DRIVE_UPLOAD_BRIDGE_URL"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "• Thư mục đích cố định: ${GoogleDriveImageService.DEFAULT_PRODUCTS_FOLDER_URL}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (canEditConfig) {
                    OutlinedTextField(
                        value = bridgeUrlInput,
                        onValueChange = {
                            bridgeUrlInput = it
                            statusErrorMessage = null
                            statusSuccessMessage = null
                        },
                        label = { Text("DRIVE_UPLOAD_BRIDGE_URL (/exec)") },
                        placeholder = { Text("https://script.google.com/macros/s/.../exec") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Link,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                    if (pasted.isNotBlank()) {
                                        bridgeUrlInput = pasted
                                        statusErrorMessage = null
                                        statusSuccessMessage = null
                                    }
                                },
                                modifier = Modifier.testTag("paste_drive_bridge_url_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentPaste,
                                    contentDescription = "Dán URL Apps Script",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        supportingText = {
                            Text(
                                text = "Chỉ chấp nhận đường dẫn HTTPS chính thức từ https://script.google.com/.../exec",
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drive_bridge_url_input")
                    )

                    OutlinedTextField(
                        value = uploadTokenInput,
                        onValueChange = {
                            uploadTokenInput = it
                            statusErrorMessage = null
                            statusSuccessMessage = null
                        },
                        label = { Text("DRIVE_UPLOAD_TOKEN (tùy chọn)") },
                        placeholder = { Text("Khớp với Script Property UPLOAD_TOKEN") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Key,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { showTokenText = !showTokenText },
                                    modifier = Modifier.testTag("toggle_drive_token_visibility_btn")
                                ) {
                                    Icon(
                                        imageVector = if (showTokenText) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = if (showTokenText) "Ẩn mã token" else "Hiện mã token",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                        if (pasted.isNotBlank()) {
                                            uploadTokenInput = pasted
                                            statusErrorMessage = null
                                            statusSuccessMessage = null
                                        }
                                    },
                                    modifier = Modifier.testTag("paste_drive_upload_token_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentPaste,
                                        contentDescription = "Dán mã DRIVE_UPLOAD_TOKEN",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        visualTransformation = if (showTokenText) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        supportingText = {
                            Text(
                                text = "Để trống nếu bạn không đặt Script Property UPLOAD_TOKEN trong Apps Script.",
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drive_upload_token_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = !isSavingConfig && !isTestingBridge,
                            onClick = {
                                scope.launch {
                                    isSavingConfig = true
                                    statusSuccessMessage = null
                                    statusErrorMessage = null
                                    val saved = DriveBridgePreferencesStore.saveCustomConfig(
                                        context = context,
                                        rawBridgeUrl = bridgeUrlInput,
                                        rawUploadToken = uploadTokenInput
                                    )
                                    isSavingConfig = false
                                    saved.onSuccess { updated ->
                                        bridgeUrlInput = updated.bridgeUrl
                                        uploadTokenInput = updated.uploadToken
                                        statusSuccessMessage = "Đã lưu cấu hình DRIVE_UPLOAD_BRIDGE_URL & DRIVE_UPLOAD_TOKEN!"
                                    }.onFailure { err ->
                                        statusErrorMessage = err.localizedMessage
                                            ?: "Cấu hình không hợp lệ."
                                    }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_drive_bridge_config_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Save,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isSavingConfig) "Đang lưu..." else "Lưu cấu hình",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }

                        OutlinedButton(
                            enabled = !isTestingBridge && !isSavingConfig,
                            onClick = {
                                scope.launch {
                                    isTestingBridge = true
                                    statusSuccessMessage = null
                                    statusErrorMessage = null
                                    val res = GoogleDriveImageService.testAutoUploadBridgeConnection(
                                        bridgeUrl = bridgeUrlInput,
                                        uploadToken = uploadTokenInput
                                    )
                                    isTestingBridge = false
                                    res.onSuccess { msg -> statusSuccessMessage = msg }
                                        .onFailure { err ->
                                            statusErrorMessage = err.localizedMessage
                                                ?: "Không thể kết nối cầu nối Apps Script."
                                        }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("test_drive_bridge_btn")
                        ) {
                            if (isTestingBridge) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(15.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.NetworkCheck,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isTestingBridge) "Đang kiểm tra..." else "Kiểm tra kết nối",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }

                    if (bridgeConfig.isCustomOverride) {
                        TextButton(
                            enabled = !isSavingConfig && !isTestingBridge,
                            onClick = {
                                scope.launch {
                                    val defaults = DriveBridgePreferencesStore.resetToBuildDefaults(context)
                                    bridgeUrlInput = defaults.bridgeUrl
                                    uploadTokenInput = defaults.uploadToken
                                    statusErrorMessage = null
                                    statusSuccessMessage = "Đã khôi phục cấu hình mặc định từ AI Studio Secrets."
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("reset_drive_bridge_config_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RestartAlt,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Khôi phục mặc định từ Secrets",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Chỉ chủ sổ hoặc thành viên có quyền chỉnh sửa sản phẩm mới được thay đổi cấu hình cầu nối Drive.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (statusSuccessMessage != null) {
                    Text(
                        text = statusSuccessMessage!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (statusErrorMessage != null) {
                    Text(
                        text = statusErrorMessage!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                HorizontalDivider()

                Text(
                    text = "Khắc phục dứt điểm lỗi quyền \"DriveApp\" (Truy cập bị từ chối):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "4 nguyên nhân phổ biến gây lỗi \"Truy cập bị từ chối: DriveApp\":\n• Chưa TÍCH DẤU ✓ vào ô quyền Google Drive trên màn hình xin quyền mới của Google (mặc định đang bỏ trống).\n• Chưa bật appsscript.json khai báo đủ scope https://www.googleapis.com/auth/drive.\n• Khi sửa triển khai cũ quên chọn \"Phiên bản mới\" (hoặc chọn nhầm Thực thi dưới dạng: Người truy cập thay vì Tôi).\n• Gmail đang đăng nhập script.google.com chưa được chia sẻ quyền Người chỉnh sửa (Editor) thư mục đích.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            GoogleDriveImageService.buildOpenDriveFolderIntent(context)
                                        )
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("open_drive_folder_share_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FolderShared,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Mở thư mục Drive", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse("https://myaccount.google.com/permissions"))
                                        )
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("open_google_permissions_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Security,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Cấp lại quyền", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                GuideStepCard(
                    step = "1",
                    title = "Dán Code.gs + bật tệp appsscript.json",
                    detail = "Trong script.google.com, dán Code.gs mới (đã tích hợp dự phòng Drive REST API v3 cho thư mục chia sẻ). Vào Cài đặt dự án (bánh răng) → bật \"Hiển thị tệp kê khai appsscript.json\" → dán nội dung appsscript.json bên dưới và bấm Lưu."
                )
                GuideStepCard(
                    step = "2",
                    title = "Chạy authorizeDrive & TÍCH ✓ ô Google Drive",
                    detail = "Chọn hàm authorizeDrive → bấm Chạy (Run) → Xem lại quyền → Nâng cao → Đi tới dự án → NHỚ TÍCH DẤU ✓ vào ô \"Xem, chỉnh sửa, tạo và xóa tệp trên Google Drive\" rồi bấm Tiếp tục. Nhật ký hiện \"OK!\" là thành công."
                )
                GuideStepCard(
                    step = "3",
                    title = "Triển khai Phiên bản mới (Tôi • Bất kỳ ai)",
                    detail = "Vào Triển khai → Quản lý triển khai → Chỉnh sửa (bút chì) → Phiên bản: chọn \"Phiên bản mới\" → Thực thi dưới dạng: Tôi (Me) → Quyền truy cập: Bất kỳ ai (Anyone) → Triển khai, sau đó bấm Kiểm tra kết nối phía trên."
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCodeTab == 0,
                        onClick = { selectedCodeTab = 0 },
                        label = { Text("Code.gs (chính + API v3)", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("drive_guide_tab_code_gs")
                    )
                    FilterChip(
                        selected = selectedCodeTab == 1,
                        onClick = { selectedCodeTab = 1 },
                        label = { Text("appsscript.json (quyền)", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("drive_guide_tab_manifest")
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (selectedCodeTab == 0) scriptSnippet else manifestSnippet,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(scriptSnippet))
                            copiedScript = true
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("copy_drive_apps_script_btn")
                    ) {
                        Icon(
                            imageVector = if (copiedScript) Icons.Filled.CheckCircle else Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (copiedScript) "Đã chép Code" else "Chép Code.gs",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(manifestSnippet))
                            copiedManifest = true
                            selectedCodeTab = 1
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("copy_drive_manifest_json_btn")
                    ) {
                        Icon(
                            imageVector = if (copiedManifest) Icons.Filled.CheckCircle else Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (copiedManifest) "Đã chép JSON" else "Chép Manifest",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://script.google.com/home/projects"))
                            )
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_apps_script_console_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Mở Google Apps Script (script.google.com)",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Đóng")
            }
        }
    )
}

@Composable
private fun GuideStepCard(
    step: String,
    title: String,
    detail: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primary
            ) {
                Text(
                    text = step,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
