package com.example.data.drive

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.BuildConfig
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DriveLinkInfo(
    val fileId: String,
    val viewUrl: String,
    val thumbnailUrl: String
)

data class PreparedProductPhoto(
    val file: File,
    val fileName: String,
    val previewBase64: String
)

data class BridgeConfigStatus(
    val isBridgeUrlConfigured: Boolean,
    val isUploadTokenConfigured: Boolean
)

/**
 * Handles:
 * 1. Strict Google Drive link validation & normalization.
 * 2. Automatic background upload of product photos directly to the default Google Drive folder
 *    (`1LCxcD3FWbGZayvWXm-KUwUaT0w1EM71N`) via a zero-OAuth Google Apps Script Web App bridge
 *    configured in AI Studio Secrets (`DRIVE_UPLOAD_BRIDGE_URL`, `DRIVE_UPLOAD_TOKEN`).
 * 3. Zero-OAuth native Google Drive Save-to-Drive / SAF fallback when the bridge is not yet configured.
 */
object GoogleDriveImageService {

    const val GOOGLE_DRIVE_PACKAGE = "com.google.android.apps.docs"
    const val DEFAULT_PRODUCTS_FOLDER_ID = "1LCxcD3FWbGZayvWXm-KUwUaT0w1EM71N"
    const val DEFAULT_PRODUCTS_FOLDER_URL =
        "https://drive.google.com/drive/folders/$DEFAULT_PRODUCTS_FOLDER_ID"
    private const val EXTRA_DRIVE_FOLDER_ID = "com.google.android.apps.docs.extra.FOLDER_ID"
    private const val PLACEHOLDER_BRIDGE_MARKER = "YOUR_SCRIPT_ID"
    private const val PLACEHOLDER_UPLOAD_TOKEN = "CHANGE_ME_UPLOAD_TOKEN"
    private const val MAX_RESPONSE_BYTES = 65_536
    private const val MAX_REDIRECT_HOPS = 3

    private val ALLOWED_HOSTS = setOf(
        "drive.google.com",
        "docs.google.com",
        "lh3.googleusercontent.com"
    )

    private val ALLOWED_BRIDGE_HOSTS = setOf(
        "script.google.com"
    )

    private val ALLOWED_BRIDGE_REDIRECT_HOSTS = setOf(
        "script.google.com",
        "script.googleusercontent.com"
    )

    private val FILE_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{10,80}$")
    private val FILE_PATH_REGEX = Regex("/(?:file/d|d)/([a-zA-Z0-9_\\-]{10,80})")
    private val FOLDER_PATH_REGEX = Regex("/drive/(?:u/\\d+/)?folders/([a-zA-Z0-9_\\-]{10,80})")
    private val APPS_SCRIPT_EXEC_PATH_REGEX =
        Regex("^/(?:a/macros/[a-zA-Z0-9.\\-]+/s|macros(?:/u/\\d+)?/s)/[a-zA-Z0-9_\\-]{15,240}/exec$")
    private val JSON_OK_TRUE_REGEX = Regex("\"ok\"\\s*:\\s*true\\b")
    private val JSON_PONG_TRUE_REGEX = Regex("\"pong\"\\s*:\\s*true\\b")
    private val JSON_FOLDER_NAME_REGEX = Regex("\"folderName\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
    private val JSON_OWNER_EMAIL_REGEX = Regex("\"ownerEmail\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
    private val JSON_FILE_ID_REGEX = Regex("\"fileId\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
    private val JSON_VIEW_URL_REGEX = Regex("\"viewUrl\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
    private val JSON_ERROR_REGEX = Regex("\"error\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")

    /**
     * Validates a Google Apps Script Web App deployment URL (`/exec`) strictly to prevent SSRF.
     * Allows ONLY HTTPS on `script.google.com` with standard port and `/macros/s/<id>/exec` path.
     */
    fun validateAppsScriptBridgeUrl(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim().trim('"', '\'')
        if (trimmed.isBlank() || trimmed.length > 500) {
            return Result.failure(IllegalArgumentException("Chưa cấu hình DRIVE_UPLOAD_BRIDGE_URL."))
        }
        if (trimmed.contains(PLACEHOLDER_BRIDGE_MARKER, ignoreCase = true)) {
            return Result.failure(
                IllegalArgumentException("DRIVE_UPLOAD_BRIDGE_URL đang là giá trị mẫu, cần gắn URL Apps Script thật trong mục Secrets.")
            )
        }
        val parsed = runCatching { URI(trimmed) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("URL Google Apps Script không hợp lệ."))
        val scheme = parsed.scheme?.lowercase()
        val host = parsed.host?.lowercase()
        val path = parsed.rawPath.orEmpty()

        if (scheme != "https" || host !in ALLOWED_BRIDGE_HOSTS || parsed.port != -1 || parsed.userInfo != null) {
            return Result.failure(
                IllegalArgumentException("Chỉ chấp nhận đường dẫn HTTPS chính thức từ https://script.google.com/macros/s/.../exec.")
            )
        }
        if (!APPS_SCRIPT_EXEC_PATH_REGEX.matches(path)) {
            return Result.failure(
                IllegalArgumentException("Đường dẫn Web App Apps Script phải có dạng https://script.google.com/macros/s/<ID>/exec.")
            )
        }
        return Result.success("https://script.google.com$path")
    }

    /**
     * Validates redirect hops returned by Google Apps Script (`script.google.com` -> `script.googleusercontent.com`).
     */
    fun validateAppsScriptRedirectUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank() || trimmed.length > 2000) return null
        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase() ?: return null
        val host = parsed.host?.lowercase() ?: return null
        if (scheme != "https" || host !in ALLOWED_BRIDGE_REDIRECT_HOSTS || parsed.port != -1 || parsed.userInfo != null) {
            return null
        }
        return trimmed
    }

    fun isAutoUploadBridgeConfigured(
        bridgeUrl: String = BuildConfig.DRIVE_UPLOAD_BRIDGE_URL
    ): Boolean = validateAppsScriptBridgeUrl(bridgeUrl).isSuccess

    fun normalizeUploadToken(
        rawToken: String = BuildConfig.DRIVE_UPLOAD_TOKEN
    ): String {
        val trimmed = rawToken.trim().trim('"', '\'')
        return if (trimmed.isBlank() || trimmed.equals(PLACEHOLDER_UPLOAD_TOKEN, ignoreCase = true)) {
            ""
        } else {
            trimmed
        }
    }

    fun getBridgeConfigStatus(
        bridgeUrl: String = BuildConfig.DRIVE_UPLOAD_BRIDGE_URL,
        uploadToken: String = BuildConfig.DRIVE_UPLOAD_TOKEN
    ): BridgeConfigStatus = BridgeConfigStatus(
        isBridgeUrlConfigured = isAutoUploadBridgeConfigured(bridgeUrl),
        isUploadTokenConfigured = normalizeUploadToken(uploadToken).isNotBlank()
    )

    /**
     * Generates the explicit `appsscript.json` manifest guaranteeing full Google Drive write scope
     * (`https://www.googleapis.com/auth/drive`), `USER_DEPLOYING` execution ("Thực thi dưới dạng: Tôi"),
     * and `ANYONE_ANONYMOUS` access ("Người có quyền truy cập: Bất kỳ ai").
     */
    fun buildAutoUploadAppsScriptManifestJson(): String = """
{
  "timeZone": "Asia/Ho_Chi_Minh",
  "exceptionLogging": "STACKDRIVER",
  "runtimeVersion": "V8",
  "webapp": {
    "executeAs": "USER_DEPLOYING",
    "access": "ANYONE_ANONYMOUS"
  },
  "oauthScopes": [
    "https://www.googleapis.com/auth/drive",
    "https://www.googleapis.com/auth/script.external_request"
  ]
}
    """.trimIndent()

    /**
     * Generates a ready-to-deploy Google Apps Script (`Code.gs`) bound strictly to the user's
     * default Google Drive product folder (`1LCxcD3FWbGZayvWXm-KUwUaT0w1EM71N`).
     * Includes:
     * - `authorizeDrive()` to force full read+write Drive OAuth consent & verify active Gmail
     * - Primary `DriveApp` upload + automatic Drive REST API v3 fallback (`supportsAllDrives=true`)
     *   for shared folders / Shared Drives where `DriveApp` throws `Access denied: DriveApp`.
     */
    fun buildAutoUploadAppsScriptSnippet(
        folderId: String = DEFAULT_PRODUCTS_FOLDER_ID
    ): String {
        val safeFolderId = folderId.trim().takeIf { FILE_ID_REGEX.matches(it) }
            ?: DEFAULT_PRODUCTS_FOLDER_ID
        return """
const FOLDER_ID = '$safeFolderId';

// BƯỚC 1 (BẮT BUỘC): Chọn hàm authorizeDrive → bấm Chạy (Run).
// Khi hộp thoại quyền hiện ra, BẮT BUỘC TÍCH DẤU ✓ vào ô quyền Google Drive rồi bấm Tiếp tục!
function authorizeDrive() {
  const email = safeEffectiveEmail();
  const folderName = resolveFolderName();
  // Kiểm tra nhanh quyền External Request cho nhánh dự phòng Drive REST API v3
  const testRes = UrlFetchApp.fetch(
    'https://www.googleapis.com/drive/v3/files/' + encodeURIComponent(FOLDER_ID) +
      '?fields=id,name&supportsAllDrives=true',
    {
      method: 'get',
      headers: { Authorization: 'Bearer ' + ScriptApp.getOAuthToken() },
      muteHttpExceptions: true
    }
  );
  if (testRes.getResponseCode() >= 400) {
    throw new Error('Drive API HTTP ' + testRes.getResponseCode() + ': ' + testRes.getContentText());
  }
  Logger.log('OK! Tài khoản ' + email + ' đã có đủ quyền ghi vào thư mục: ' + folderName);
  return { ok: true, ownerEmail: email, folderName: folderName };
}

function doGet() {
  try {
    return jsonOut({
      ok: true,
      status: 'ready',
      folderId: FOLDER_ID,
      folderName: resolveFolderName(),
      ownerEmail: safeEffectiveEmail()
    });
  } catch (err) {
    return jsonOut({
      ok: false,
      error: String(err),
      ownerEmail: safeEffectiveEmail()
    });
  }
}

function doPost(e) {
  const ownerEmail = safeEffectiveEmail();
  try {
    const raw = (e && e.postData && e.postData.contents) ? e.postData.contents : '{}';
    const data = JSON.parse(raw);
    const expectedToken = PropertiesService.getScriptProperties().getProperty('UPLOAD_TOKEN');
    if (expectedToken && data.token !== expectedToken) {
      return jsonOut({ ok: false, error: 'Sai mã xác thực UPLOAD_TOKEN', ownerEmail: ownerEmail });
    }
    if (data.ping === true) {
      return jsonOut({
        ok: true,
        pong: true,
        folderName: resolveFolderName(),
        ownerEmail: ownerEmail
      });
    }
    const safeName = String(data.fileName || ('SP_' + Date.now() + '.jpg'))
      .replace(/[^a-zA-Z0-9._-]/g, '_');
    const bytes = Utilities.base64Decode(data.imageBase64 || '');
    if (!bytes.length) {
      return jsonOut({ ok: false, error: 'Không nhận được dữ liệu ảnh', ownerEmail: ownerEmail });
    }

    let fileId = '';
    try {
      const folder = DriveApp.getFolderById(FOLDER_ID);
      const blob = Utilities.newBlob(bytes, 'image/jpeg', safeName);
      const file = folder.createFile(blob);
      try {
        file.setSharing(DriveApp.Access.ANYONE_WITH_LINK, DriveApp.Permission.VIEW);
      } catch (_shareErr) {
        // Giữ nguyên quyền chia sẻ thừa kế từ thư mục đích
      }
      fileId = file.getId();
    } catch (_driveAppErr) {
      // Dự phòng Drive REST API v3 (hỗ trợ cả Thư mục chia sẻ & Shared Drive)
      fileId = uploadViaDriveRestApiV3(safeName, bytes);
    }

    return jsonOut({
      ok: true,
      fileId: fileId,
      viewUrl: 'https://drive.google.com/file/d/' + fileId + '/view',
      ownerEmail: ownerEmail
    });
  } catch (err) {
    return jsonOut({ ok: false, error: String(err), ownerEmail: ownerEmail });
  }
}

function resolveFolderName() {
  try {
    const folder = DriveApp.getFolderById(FOLDER_ID);
    return folder.getName();
  } catch (driveAppErr) {
    const res = UrlFetchApp.fetch(
      'https://www.googleapis.com/drive/v3/files/' + encodeURIComponent(FOLDER_ID) +
        '?fields=id,name&supportsAllDrives=true',
      {
        method: 'get',
        headers: { Authorization: 'Bearer ' + ScriptApp.getOAuthToken() },
        muteHttpExceptions: true
      }
    );
    if (res.getResponseCode() >= 200 && res.getResponseCode() < 300) {
      const parsed = JSON.parse(res.getContentText() || '{}');
      if (parsed.name) return parsed.name;
    }
    throw driveAppErr;
  }
}

function uploadViaDriveRestApiV3(fileName, bytes) {
  const token = ScriptApp.getOAuthToken();
  const boundary = 'ketoan_tt99_' + Date.now();
  const metadata = JSON.stringify({ name: fileName, parents: [FOLDER_ID], mimeType: 'image/jpeg' });
  const headerPart =
    '--' + boundary + '\r\n' +
    'Content-Type: application/json; charset=UTF-8\r\n\r\n' +
    metadata + '\r\n' +
    '--' + boundary + '\r\n' +
    'Content-Type: image/jpeg\r\n\r\n';
  const footerPart = '\r\n--' + boundary + '--';
  const payload = Utilities.newBlob(headerPart).getBytes()
    .concat(bytes)
    .concat(Utilities.newBlob(footerPart).getBytes());

  const res = UrlFetchApp.fetch(
    'https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&supportsAllDrives=true&fields=id',
    {
      method: 'post',
      contentType: 'multipart/related; boundary=' + boundary,
      headers: { Authorization: 'Bearer ' + token },
      payload: payload,
      muteHttpExceptions: true
    }
  );
  const code = res.getResponseCode();
  const bodyText = res.getContentText() || '';
  if (code < 200 || code >= 300) {
    throw new Error('DriveApp & Drive API HTTP ' + code + ': ' + bodyText);
  }
  const uploaded = JSON.parse(bodyText);
  if (!uploaded.id) throw new Error('Không nhận được fileId từ Drive API');
  try {
    UrlFetchApp.fetch(
      'https://www.googleapis.com/drive/v3/files/' + encodeURIComponent(uploaded.id) +
        '/permissions?supportsAllDrives=true',
      {
        method: 'post',
        contentType: 'application/json',
        headers: { Authorization: 'Bearer ' + token },
        payload: JSON.stringify({ role: 'reader', type: 'anyone' }),
        muteHttpExceptions: true
      }
    );
  } catch (_permErr) {
    // Giữ quyền thừa kế từ thư mục nếu chính sách hạn chế chia sẻ công khai
  }
  return uploaded.id;
}

function safeEffectiveEmail() {
  try {
    return Session.getEffectiveUser().getEmail() || '';
  } catch (_e) {
    return '';
  }
}

function jsonOut(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
        """.trimIndent()
    }

    /**
     * Pure-Kotlin JSON serializer for the Apps Script upload payload.
     */
    fun buildUploadPayloadJson(
        folderId: String = DEFAULT_PRODUCTS_FOLDER_ID,
        fileName: String,
        imageBase64: String,
        uploadToken: String = ""
    ): String {
        val sb = StringBuilder(imageBase64.length + 256)
        sb.append('{')
        sb.append("\"folderId\":\"").append(escapeJsonString(folderId)).append("\",")
        sb.append("\"fileName\":\"").append(escapeJsonString(fileName)).append("\",")
        sb.append("\"mimeType\":\"image/jpeg\",")
        if (uploadToken.isNotBlank()) {
            sb.append("\"token\":\"").append(escapeJsonString(uploadToken)).append("\",")
        }
        sb.append("\"imageBase64\":\"").append(escapeJsonString(imageBase64)).append('"')
        sb.append('}')
        return sb.toString()
    }

    /**
     * Pure-Kotlin parser for the JSON returned by the Google Apps Script Web App.
     */
    fun parseBridgeUploadResponse(rawBody: String): Result<DriveLinkInfo> {
        val body = rawBody.trim()
        if (body.isBlank()) {
            return Result.failure(IllegalStateException("Máy chủ Google Apps Script không trả về dữ liệu."))
        }
        if (body.startsWith("<", ignoreCase = true)) {
            return Result.failure(
                IllegalStateException(
                    "Apps Script chưa bật quyền \"Ai cũng có quyền truy cập (Anyone)\". Hãy triển khai lại Web App với quyền Anyone."
                )
            )
        }
        if (!JSON_OK_TRUE_REGEX.containsMatchIn(body)) {
            val serverErr = JSON_ERROR_REGEX.find(body)?.groupValues?.getOrNull(1)
                ?.let(::unescapeJsonBasic)
                ?.takeIf { it.isNotBlank() }
            val ownerEmail = JSON_OWNER_EMAIL_REGEX.find(body)?.groupValues?.getOrNull(1)
                ?.let(::unescapeJsonBasic)
                ?.trim()
                .orEmpty()
            return Result.failure(
                IllegalStateException(
                    serverErr?.let { formatBridgeServerError(it, ownerEmail) }
                        ?: "Google Apps Script từ chối yêu cầu tải ảnh. Hãy kiểm tra quyền thư mục và UPLOAD_TOKEN."
                )
            )
        }

        val rawFileId = JSON_FILE_ID_REGEX.find(body)?.groupValues?.getOrNull(1)
            ?.let(::unescapeJsonBasic)
            ?.trim()
            .orEmpty()
        val rawViewUrl = JSON_VIEW_URL_REGEX.find(body)?.groupValues?.getOrNull(1)
            ?.let(::unescapeJsonBasic)
            ?.trim()
            .orEmpty()

        val validFileId = when {
            FILE_ID_REGEX.matches(rawFileId) -> rawFileId
            else -> extractDriveFileId(rawViewUrl)
        } ?: return Result.failure(
            IllegalStateException("Phản hồi tải ảnh không chứa mã tệp Google Drive hợp lệ.")
        )

        return Result.success(
            DriveLinkInfo(
                fileId = validFileId,
                viewUrl = canonicalViewUrl(validFileId),
                thumbnailUrl = thumbnailPreviewUrl(validFileId)
            )
        )
    }

    /**
     * Automatically compresses and uploads a picked product photo directly into the default
     * Google Drive folder (`1LCxcD3FWbGZayvWXm-KUwUaT0w1EM71N`) via the configured HTTPS
     * Google Apps Script Web App bridge — with zero Android OAuth consent screen.
     */
    suspend fun uploadProductImageAutomaticallyToDefaultFolder(
        context: Context,
        imageUri: Uri,
        productCode: String,
        bridgeUrl: String? = null,
        uploadToken: String? = null
    ): Result<DriveLinkInfo> = withContext(Dispatchers.IO) {
        val resolvedConfig = if (bridgeUrl == null || uploadToken == null) {
            DriveBridgePreferencesStore.readResolvedConfig(context)
        } else {
            null
        }
        val effectiveBridgeUrl = bridgeUrl ?: resolvedConfig?.bridgeUrl ?: BuildConfig.DRIVE_UPLOAD_BRIDGE_URL
        val effectiveUploadToken = uploadToken ?: resolvedConfig?.uploadToken ?: BuildConfig.DRIVE_UPLOAD_TOKEN

        val validatedUrl = validateAppsScriptBridgeUrl(effectiveBridgeUrl).getOrElse {
            return@withContext Result.failure(it)
        }
        try {
            val jpegBytes = compressImageUriToJpeg(context, imageUri, maxDim = 1280, quality = 85)
                ?.let { bytes ->
                    if (bytes.size <= 1_800_000) bytes
                    else compressImageUriToJpeg(context, imageUri, maxDim = 960, quality = 76) ?: bytes
                }
                ?: return@withContext Result.failure(
                    IllegalStateException("Không thể đọc dữ liệu ảnh đã chọn. Vui lòng thử ảnh khác.")
                )

            val safeCode = productCode.trim()
                .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                .ifBlank { "SP" }
            val fileName = "${safeCode}_${System.currentTimeMillis()}.jpg"
            val encodedBase64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
            val payloadBytes = buildUploadPayloadJson(
                folderId = DEFAULT_PRODUCTS_FOLDER_ID,
                fileName = fileName,
                imageBase64 = encodedBase64,
                uploadToken = normalizeUploadToken(effectiveUploadToken)
            ).toByteArray(Charsets.UTF_8)

            val responseBody = executeAppsScriptPostWithSafeRedirects(
                initialUrl = validatedUrl,
                payloadBytes = payloadBytes
            ).getOrElse { return@withContext Result.failure(it) }

            parseBridgeUploadResponse(responseBody)
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "Không thể tự động tải ảnh lên Google Drive: ${e.localizedMessage ?: "Lỗi kết nối mạng"}"
                )
            )
        }
    }

    /**
     * Verifies the currently configured Apps Script bridge URL and optional upload token
     * without creating any file in Google Drive.
     */
    suspend fun testAutoUploadBridgeConnection(
        bridgeUrl: String = BuildConfig.DRIVE_UPLOAD_BRIDGE_URL,
        uploadToken: String = BuildConfig.DRIVE_UPLOAD_TOKEN
    ): Result<String> = withContext(Dispatchers.IO) {
        val validatedUrl = validateAppsScriptBridgeUrl(bridgeUrl).getOrElse {
            return@withContext Result.failure(it)
        }
        try {
            val normalizedToken = normalizeUploadToken(uploadToken)
            val payload = buildString {
                append("{\"ping\":true,\"folderId\":\"")
                append(escapeJsonString(DEFAULT_PRODUCTS_FOLDER_ID))
                append('"')
                if (normalizedToken.isNotBlank()) {
                    append(",\"token\":\"")
                    append(escapeJsonString(normalizedToken))
                    append('"')
                }
                append('}')
            }.toByteArray(Charsets.UTF_8)

            val responseBody = executeAppsScriptPostWithSafeRedirects(
                initialUrl = validatedUrl,
                payloadBytes = payload
            ).getOrElse { return@withContext Result.failure(it) }

            parseBridgePingResponse(responseBody)
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "Không thể kết nối cầu nối Google Drive: ${e.localizedMessage ?: "Lỗi mạng"}"
                )
            )
        }
    }

    fun parseBridgePingResponse(rawBody: String): Result<String> {
        val body = rawBody.trim()
        if (body.isBlank()) {
            return Result.failure(IllegalStateException("Cầu nối Google Apps Script không phản hồi dữ liệu."))
        }
        if (body.startsWith("<", ignoreCase = true)) {
            return Result.failure(
                IllegalStateException(
                    "Web App Apps Script chưa bật quyền \"Bất kỳ ai (Anyone)\". Hãy triển khai lại và chọn Anyone."
                )
            )
        }
        if (JSON_OK_TRUE_REGEX.containsMatchIn(body) && JSON_PONG_TRUE_REGEX.containsMatchIn(body)) {
            val folderName = JSON_FOLDER_NAME_REGEX.find(body)?.groupValues?.getOrNull(1)
                ?.let(::unescapeJsonBasic)
                ?.trim()
                .orEmpty()
            return Result.success(
                if (folderName.isNotBlank()) {
                    "Kết nối DriveApp thành công tới thư mục \"$folderName\"! Sẵn sàng tự động upload."
                } else {
                    "Kết nối cầu nối Drive & mã xác thực thành công! Sẵn sàng tự động upload."
                }
            )
        }
        val errMsg = JSON_ERROR_REGEX.find(body)?.groupValues?.getOrNull(1)
            ?.let(::unescapeJsonBasic)
            ?.trim()
            .orEmpty()
        val ownerEmail = JSON_OWNER_EMAIL_REGEX.find(body)?.groupValues?.getOrNull(1)
            ?.let(::unescapeJsonBasic)
            ?.trim()
            .orEmpty()
        // Compatible with earlier deployed Apps Script (before ping support): reaching the empty-image check
        // proves both Web App access and UPLOAD_TOKEN verification succeeded!
        if (errMsg.contains("Không nhận được dữ liệu ảnh", ignoreCase = true) ||
            errMsg.contains("Empty image payload", ignoreCase = true)
        ) {
            return Result.success("Kết nối cầu nối Drive & mã xác thực thành công! Sẵn sàng tự động upload.")
        }
        return Result.failure(
            IllegalStateException(
                if (errMsg.isNotBlank()) {
                    formatBridgeServerError(errMsg, ownerEmail)
                } else {
                    "Cầu nối Drive phản hồi chưa hợp lệ. Hãy kiểm tra lại URL /exec và UPLOAD_TOKEN."
                }
            )
        )
    }

    /**
     * Translates common Google Apps Script runtime errors (especially `Access denied: DriveApp`
     * and Drive REST API 403/404 permission errors) into exact Vietnamese remediation steps.
     */
    fun formatBridgeServerError(rawServerError: String, ownerEmail: String = ""): String {
        val clean = rawServerError.trim()
        val accountHint = if (ownerEmail.isNotBlank()) " (tài khoản chạy script: $ownerEmail)" else ""
        val isDrivePermissionError = (
            clean.contains("DriveApp", ignoreCase = true) ||
                clean.contains("Drive API", ignoreCase = true) ||
                clean.contains("insufficientPermissions", ignoreCase = true) ||
                clean.contains("ACCESS_TOKEN_SCOPE_INSUFFICIENT", ignoreCase = true) ||
                clean.contains("HTTP 403", ignoreCase = true) ||
                clean.contains("HTTP 401", ignoreCase = true)
            ) && (
            clean.contains("Truy cập bị từ chối", ignoreCase = true) ||
                clean.contains("Access denied", ignoreCase = true) ||
                clean.contains("permission", ignoreCase = true) ||
                clean.contains("không có quyền", ignoreCase = true) ||
                clean.contains("insufficient", ignoreCase = true) ||
                clean.contains("HTTP 403", ignoreCase = true) ||
                clean.contains("HTTP 401", ignoreCase = true) ||
                clean.contains("forbidden", ignoreCase = true)
            )
        if (isDrivePermissionError) {
            return "Lỗi quyền DriveApp$accountHint: Script chưa được cấp đủ quyền ghi Google Drive hoặc triển khai cũ. Khắc phục nhanh: (1) Dán đủ Code.gs + appsscript.json mới; (2) Chạy hàm authorizeDrive → nhớ TÍCH ✓ ô quyền Google Drive trên màn hình xác nhận Google; (3) Vào Triển khai → Quản lý triển khai → Chỉnh sửa → BẮT BUỘC chọn \"Phiên bản mới\" (Thực thi: Tôi • Truy cập: Bất kỳ ai); (4) Đảm bảo Gmail chạy script là Người chỉnh sửa (Editor) thư mục đích."
        }
        if (clean.contains("No item with the given ID", ignoreCase = true) ||
            clean.contains("Không tìm thấy mục nào có ID", ignoreCase = true) ||
            clean.contains("HTTP 404", ignoreCase = true) ||
            clean.contains("File not found", ignoreCase = true)
        ) {
            return "Tài khoản chạy Apps Script$accountHint chưa có quyền vào thư mục $DEFAULT_PRODUCTS_FOLDER_ID. Hãy mở thư mục Drive và chia sẻ quyền Người chỉnh sửa (Editor) cho đúng Gmail triển khai Apps Script."
        }
        return "Lỗi tải ảnh lên Drive: $clean"
    }

    private fun executeAppsScriptPostWithSafeRedirects(
        initialUrl: String,
        payloadBytes: ByteArray
    ): Result<String> {
        var currentUrl = initialUrl
        var isPost = true

        for (hop in 0..MAX_REDIRECT_HOPS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                requestMethod = if (isPost) "POST" else "GET"
                setRequestProperty("Accept", "application/json")
                if (isPost) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setFixedLengthStreamingMode(payloadBytes.size)
                }
            }
            try {
                if (isPost) {
                    conn.outputStream.use { out ->
                        out.write(payloadBytes)
                        out.flush()
                    }
                }
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val location = conn.getHeaderField("Location").orEmpty()
                    val resolved = runCatching { URI(currentUrl).resolve(location).toString() }
                        .getOrDefault("")
                    val resolvedHost = runCatching { URI(resolved).host?.lowercase() }.getOrNull()
                    if (resolvedHost == "accounts.google.com") {
                        return Result.failure(
                            IllegalStateException(
                                "Apps Script đang yêu cầu đăng nhập. Vào Triển khai → Quản lý triển khai → đổi 'Người có quyền truy cập' thành 'Bất kỳ ai (Anyone)'."
                            )
                        )
                    }
                    val safeNext = validateAppsScriptRedirectUrl(resolved)
                        ?: return Result.failure(
                            IllegalStateException("Chuyển hướng không hợp lệ từ Google Apps Script.")
                        )
                    currentUrl = safeNext
                    // Google Apps Script Web App returns 302 to script.googleusercontent.com/macros/echo
                    // which MUST be retrieved via GET after doPost completes.
                    isPost = false
                    continue
                }
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.use { readLimitedUtf8(it, MAX_RESPONSE_BYTES) }.orEmpty()
                return if (code in 200..299) {
                    Result.success(body)
                } else {
                    Result.failure(
                        IllegalStateException("Google Apps Script phản hồi lỗi HTTP $code.")
                    )
                }
            } finally {
                conn.disconnect()
            }
        }
        return Result.failure(IllegalStateException("Quá nhiều lượt chuyển hướng từ Google Apps Script."))
    }

    private fun readLimitedUtf8(stream: InputStream, maxBytes: Int): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        while (total < maxBytes) {
            val read = stream.read(buf, 0, minOf(buf.size, maxBytes - total))
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun escapeJsonString(value: String): String {
        val sb = StringBuilder(value.length + 16)
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append(String.format("\\u%04x", ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        return sb.toString()
    }

    private fun unescapeJsonBasic(value: String): String =
        value
            .replace("\\/", "/")
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .replace("\\n", "\n")

    /**
     * Extracts and validates a Google Drive file ID from a user-supplied HTTPS Google Drive link.
     * Rejects non-HTTPS schemes (`http:`, `javascript:`, `data:`) and non-Google-Drive domains.
     */
    fun extractDriveFileId(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank() || trimmed.length > 500) return null

        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase() ?: return null
        val host = parsed.host?.lowercase() ?: return null
        if (scheme != "https" || host !in ALLOWED_HOSTS) return null

        val path = parsed.rawPath.orEmpty()
        val pathMatch = FILE_PATH_REGEX.find(path)
        if (pathMatch != null) {
            val candidate = pathMatch.groupValues[1]
            if (FILE_ID_REGEX.matches(candidate)) return candidate
        }

        val query = parsed.rawQuery.orEmpty()
        if (query.isNotBlank()) {
            query.split("&").forEach { pair ->
                val parts = pair.split("=", limit = 2)
                if (parts.size == 2 && parts[0].equals("id", ignoreCase = true)) {
                    val decoded = runCatching { URLDecoder.decode(parts[1], "UTF-8") }.getOrNull()
                    if (decoded != null && FILE_ID_REGEX.matches(decoded)) {
                        return decoded
                    }
                }
            }
        }
        return null
    }

    fun extractDriveFolderId(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank() || trimmed.length > 500) return null
        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase() ?: return null
        val host = parsed.host?.lowercase() ?: return null
        if (scheme != "https" || host != "drive.google.com") return null
        val match = FOLDER_PATH_REGEX.find(parsed.rawPath.orEmpty()) ?: return null
        val candidate = match.groupValues[1]
        return candidate.takeIf { FILE_ID_REGEX.matches(it) }
    }

    fun canonicalFolderUrl(folderId: String = DEFAULT_PRODUCTS_FOLDER_ID): String =
        "https://drive.google.com/drive/folders/${folderId.trim().ifBlank { DEFAULT_PRODUCTS_FOLDER_ID }}"

    fun canonicalViewUrl(fileId: String): String =
        "https://drive.google.com/file/d/$fileId/view"

    fun thumbnailPreviewUrl(fileId: String, sizePx: Int = 800): String =
        "https://drive.google.com/thumbnail?id=$fileId&sz=w$sizePx"

    fun directDownloadUrl(fileId: String): String =
        "https://drive.google.com/uc?export=view&id=$fileId"

    /**
     * Validates an optional Google Drive URL input and normalizes it to canonical HTTPS form.
     * Returns null inside Result.success when input is blank (image removed).
     */
    fun validateAndNormalizeDriveUrl(rawInput: String): Result<DriveLinkInfo?> {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return Result.success(null)
        if (extractDriveFolderId(trimmed) != null) {
            return Result.failure(
                IllegalArgumentException(
                    "Đây là liên kết thư mục Google Drive. Hãy mở ảnh cụ thể bên trong thư mục rồi chọn Chia sẻ → Sao chép đường liên kết ảnh."
                )
            )
        }
        val fileId = extractDriveFileId(trimmed)
            ?: return Result.failure(
                IllegalArgumentException(
                    "Liên kết ảnh phải là đường dẫn HTTPS hợp lệ từ Google Drive (VD: https://drive.google.com/file/d/.../view)."
                )
            )
        return Result.success(
            DriveLinkInfo(
                fileId = fileId,
                viewUrl = canonicalViewUrl(fileId),
                thumbnailUrl = thumbnailPreviewUrl(fileId)
            )
        )
    }

    /**
     * Prepares a picked image for native Google Drive upload:
     * 1) Saves a crisp JPEG copy in `cacheDir/exports/` for FileProvider sharing to Google Drive.
     * 2) Produces a compact Base64 preview (<= 240,000 chars) so the product displays and syncs immediately.
     */
    suspend fun prepareProductJpegForDriveUpload(
        context: Context,
        imageUri: Uri,
        productCode: String
    ): Result<PreparedProductPhoto> = withContext(Dispatchers.IO) {
        try {
            val highQualityJpeg = compressImageUriToJpeg(context, imageUri, maxDim = 1280, quality = 86)
                ?: return@withContext Result.failure(
                    IllegalStateException("Không thể đọc dữ liệu ảnh đã chọn. Vui lòng thử ảnh khác.")
                )
            val safeCode = productCode.trim()
                .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                .ifBlank { "SP" }
            val fileName = "${safeCode}_${System.currentTimeMillis()}.jpg"
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(exportDir, fileName).apply { writeBytes(highQualityJpeg) }

            val previewBase64 = compressImageUriToBase64(context, imageUri).getOrDefault("")
            Result.success(
                PreparedProductPhoto(
                    file = outFile,
                    fileName = fileName,
                    previewBase64 = previewBase64
                )
            )
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("Không thể chuẩn bị ảnh để lưu lên Drive: ${e.localizedMessage ?: "Lỗi tệp"}")
            )
        }
    }

    /**
     * Builds an Android intent that opens the official Google Drive app's "Save to Drive" screen
     * directly (when installed), targeting the default product folder hint, or the system share sheet
     * otherwise — with zero OAuth consent blocks.
     */
    fun buildSaveToDriveIntent(
        context: Context,
        imageFile: File,
        displayTitle: String,
        targetFolderId: String = DEFAULT_PRODUCTS_FOLDER_ID
    ): Intent {
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            imageFile
        )
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, displayTitle)
            putExtra(Intent.EXTRA_TITLE, displayTitle)
            if (targetFolderId.isNotBlank()) {
                putExtra(EXTRA_DRIVE_FOLDER_ID, targetFolderId)
            }
            clipData = ClipData.newUri(context.contentResolver, displayTitle, contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val driveDirectIntent = Intent(baseIntent).setPackage(GOOGLE_DRIVE_PACKAGE)
        val canOpenDriveDirectly = context.packageManager
            .resolveActivity(driveDirectIntent, 0) != null

        return if (canOpenDriveDirectly) {
            driveDirectIntent
        } else {
            Intent.createChooser(baseIntent, "Lưu ảnh sản phẩm lên Google Drive")
        }
    }

    /**
     * Builds an intent opening the configured default Google Drive product folder directly in
     * the official Google Drive app (if installed) or the browser otherwise.
     */
    fun buildOpenDriveFolderIntent(
        context: Context,
        folderUrl: String = DEFAULT_PRODUCTS_FOLDER_URL
    ): Intent {
        val safeUrl = extractDriveFolderId(folderUrl)?.let { canonicalFolderUrl(it) }
            ?: DEFAULT_PRODUCTS_FOLDER_URL
        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl))
        val driveIntent = Intent(viewIntent).setPackage(GOOGLE_DRIVE_PACKAGE)
        val canOpenInDriveApp = context.packageManager
            .resolveActivity(driveIntent, 0) != null
        return if (canOpenInDriveApp) driveIntent else viewIntent
    }

    /**
     * Compresses a picked photo into a compact JPEG Base64 string guaranteed to fit within
     * Firestore's product image limit (<= 240,000 chars, under the 300,000 rule cap).
     */
    suspend fun compressImageUriToBase64(
        context: Context,
        uri: Uri,
        maxBase64Chars: Int = 240_000
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val attempts = listOf(
                800 to 82,
                720 to 72,
                640 to 62,
                512 to 58,
                420 to 50
            )
            for ((dim, quality) in attempts) {
                val bytes = compressImageUriToJpeg(context, uri, maxDim = dim, quality = quality)
                    ?: return@withContext Result.failure(
                        IllegalStateException("Không thể đọc dữ liệu ảnh đã chọn. Vui lòng thử ảnh khác.")
                    )
                val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                if (encoded.length <= maxBase64Chars) {
                    return@withContext Result.success(encoded)
                }
            }
            Result.failure(
                IllegalStateException("Ảnh quá lớn để nén trực tiếp. Vui lòng chọn ảnh nhẹ hơn hoặc dán liên kết Google Drive.")
            )
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("Không thể xử lý ảnh đã chọn: ${e.localizedMessage ?: "Lỗi đọc tệp"}")
            )
        }
    }

    private fun compressImageUriToJpeg(
        context: Context,
        uri: Uri,
        maxDim: Int = 1280,
        quality: Int = 84
    ): ByteArray? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            var sampleSize = 1
            while (max(srcW / sampleSize, srcH / sampleSize) > maxDim * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val longest = max(decoded.width, decoded.height)
            val scaled: Bitmap = if (longest > maxDim) {
                val scale = maxDim.toFloat() / longest.toFloat()
                Bitmap.createScaledBitmap(
                    decoded,
                    max(1, (decoded.width * scale).roundToInt()),
                    max(1, (decoded.height * scale).roundToInt()),
                    true
                )
            } else {
                decoded
            }

            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
            out.toByteArray()
        } catch (_: Exception) {
            null
        }
    }
}
