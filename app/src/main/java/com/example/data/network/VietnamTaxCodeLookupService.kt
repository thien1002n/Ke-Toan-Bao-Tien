package com.example.data.network

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class TaxBusinessInfo(
    val taxCode: String,
    val name: String,
    val address: String,
    val shortName: String = "",
    val representative: String = "",
    val status: String = "",
    val statusCode: String = "",
    val taxAuthority: String = "",
    val sourceLabel: String = "",
    val isOfficialGdt: Boolean = false
) {
    val isInactiveStatus: Boolean
        get() {
            val normalizedCode = statusCode.trim()
            if (normalizedCode in setOf("01", "03", "05", "06", "07")) return true
            val lowered = status.lowercase()
            return lowered.contains("ngừng") ||
                lowered.contains("không hoạt động") ||
                lowered.contains("giải thể") ||
                lowered.contains("chấm dứt") ||
                lowered.contains("phá sản")
        }
}

object VietnamTaxCodeLookupService {

    const val GDT_PORTAL_URL = "https://tracuunnt.gdt.gov.vn/tcnnt/mstdn.jsp"

    private val VALID_MST_REGEX = Regex("^[0-9]{10}(-[0-9]{3})?$")

    /**
     * Normalizes a Vietnamese enterprise/branch tax code:
     * - Strips spaces and non-digit/hyphen characters.
     * - Converts 13 raw digits (e.g., "0316956049001") into canonical "0316956049-001".
     * Returns null if not a valid 10-digit or 10+3 branch tax code.
     */
    fun normalizeTaxCode(raw: String): String? {
        val compact = raw.trim().replace(" ", "")
        if (compact.matches(VALID_MST_REGEX)) return compact
        val digitsOnly = compact.filter { it.isDigit() }
        return when (digitsOnly.length) {
            10 -> digitsOnly
            13 -> "${digitsOnly.substring(0, 10)}-${digitsOnly.substring(10, 13)}"
            else -> null
        }
    }

    /**
     * Looks up official Vietnamese business name, registered address, managing tax authority,
     * and taxpayer status by MST, strictly prioritizing Tổng cục Thuế (General Department of Taxation):
     * 1. Priority 1: Tổng cục Thuế public e-invoice registration endpoint
     *    (https://hoadondientu.gdt.gov.vn:30000/category/public/dsdkts/{taxCode}/manager)
     * 2. Priority 2: Esgoo public MST API synced with Tổng cục Thuế (includes status & representative)
     *    (https://esgoo.net/api-mst/{taxCode}.htm)
     * 3. Priority 3: VietQR public business API fallback
     *    (https://api.vietqr.io/v2/business/{taxCode})
     */
    suspend fun lookupByTaxCode(rawTaxCode: String): Result<TaxBusinessInfo> = withContext(Dispatchers.IO) {
        val normalized = normalizeTaxCode(rawTaxCode)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Mã số thuế phải gồm 10 chữ số (hoặc 13 số dạng XXXXXXXXXX-XXX).")
            )

        var lastError: String? = null

        // 1. Priority #1: Tổng cục Thuế (hoadondientu.gdt.gov.vn public taxpayer registration endpoint)
        runCatching {
            val body = httpGet(
                urlString = "https://hoadondientu.gdt.gov.vn:30000/category/public/dsdkts/$normalized/manager",
                connectTimeoutMs = 4_500,
                readTimeoutMs = 5_500,
                extraHeaders = mapOf(
                    "Origin" to "https://hoadondientu.gdt.gov.vn",
                    "Referer" to "https://hoadondientu.gdt.gov.vn/"
                )
            )
            parseGdtPublicResponse(body, normalized)
        }.onSuccess { parsed ->
            if (parsed != null) return@withContext Result.success(parsed)
        }.onFailure { err ->
            lastError = err.localizedMessage
        }

        // 2. Priority #2: Esgoo public MST endpoint (synced with Tổng cục Thuế: includes tinhtrang & daidien)
        runCatching {
            val body = httpGet("https://esgoo.net/api-mst/$normalized.htm")
            parseEsgooResponse(body, normalized)
        }.onSuccess { parsed ->
            if (parsed != null) return@withContext Result.success(parsed)
        }.onFailure { err ->
            lastError = err.localizedMessage
        }

        // 3. Priority #3: VietQR public business endpoint fallback
        runCatching {
            val body = httpGet("https://api.vietqr.io/v2/business/$normalized")
            parseVietQrResponse(body, normalized)
        }.onSuccess { parsed ->
            if (parsed != null) return@withContext Result.success(parsed)
        }.onFailure { err ->
            lastError = err.localizedMessage
        }

        val message = if (!lastError.isNullOrBlank()) {
            "Không thể kết nối tra cứu MST $normalized từ Tổng cục Thuế và dữ liệu công khai. Vui lòng kiểm tra mạng hoặc đối chiếu trực tiếp trên cổng Tổng cục Thuế."
        } else {
            "Không tìm thấy thông tin doanh nghiệp cho MST $normalized."
        }
        Result.failure(IllegalStateException(message))
    }

    private fun httpGet(
        urlString: String,
        connectTimeoutMs: Int = 6_500,
        readTimeoutMs: Int = 7_500,
        extraHeaders: Map<String, String> = emptyMap()
    ): String {
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json, text/plain, */*")
            setRequestProperty("User-Agent", "KeToanTT99-Android/1.0")
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            val statusCode = connection.responseCode
            val stream = if (statusCode in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { input ->
                BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).readText()
            }.orEmpty()
            if (statusCode !in 200..299) {
                error("HTTP $statusCode")
            }
            return body
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Parses JSON returned by Tổng cục Thuế (hoadondientu.gdt.gov.vn) taxpayer registration endpoint.
     * Supports both top-level JSON objects and {"data": {...}} envelopes.
     */
    internal fun parseGdtPublicResponse(json: String, fallbackTaxCode: String): TaxBusinessInfo? {
        if (json.isBlank()) return null
        val targetObj = extractJsonObject(json, "data") ?: json.trim().takeIf { it.startsWith("{") } ?: return null

        val name = firstNonBlank(
            extractJsonString(targetObj, "tennnt"),
            extractJsonString(targetObj, "tenNNT"),
            extractJsonString(targetObj, "ten"),
            extractJsonString(targetObj, "name")
        )
        val address = firstNonBlank(
            extractJsonString(targetObj, "dchinnt"),
            extractJsonString(targetObj, "dctsdchi"),
            extractJsonString(targetObj, "dchiNNT"),
            extractJsonString(targetObj, "diaChi"),
            extractJsonString(targetObj, "diachi"),
            extractJsonString(targetObj, "address")
        )
        if (name.isBlank() && address.isBlank()) return null

        val mst = firstNonBlank(
            extractJsonString(targetObj, "mst"),
            extractJsonString(targetObj, "taxcode"),
            extractJsonString(targetObj, "taxCode")
        ).ifBlank { fallbackTaxCode }

        val statusCode = firstNonBlank(
            extractJsonString(targetObj, "tthai"),
            extractJsonString(targetObj, "trangThaiCode"),
            extractJsonString(targetObj, "statusCode")
        )
        val rawStatusLabel = firstNonBlank(
            extractJsonString(targetObj, "tenTthai"),
            extractJsonString(targetObj, "tentthai"),
            extractJsonString(targetObj, "trangThai"),
            extractJsonString(targetObj, "status")
        )
        val status = rawStatusLabel.ifBlank { mapGdtStatusCode(statusCode) }

        val taxAuthority = firstNonBlank(
            extractJsonString(targetObj, "tenCqt"),
            extractJsonString(targetObj, "tencqt"),
            extractJsonString(targetObj, "cqThu"),
            extractJsonString(targetObj, "cqt"),
            extractJsonString(targetObj, "taxAuthority")
        )
        val representative = firstNonBlank(
            extractJsonString(targetObj, "nguoiDaiDien"),
            extractJsonString(targetObj, "daidien"),
            extractJsonString(targetObj, "representative")
        )

        return TaxBusinessInfo(
            taxCode = mst,
            name = name.take(140),
            address = address.take(220),
            representative = representative.take(100),
            status = status.take(120),
            statusCode = statusCode.take(12),
            taxAuthority = taxAuthority.take(120),
            sourceLabel = "Tổng cục Thuế",
            isOfficialGdt = true
        )
    }

    internal fun mapGdtStatusCode(code: String): String = when (code.trim()) {
        "00" -> "NNT đang hoạt động (đã được cấp GCN ĐKT)"
        "01" -> "NNT ngừng hoạt động và đã hoàn thành thủ tục chấm dứt hiệu lực MST"
        "03" -> "NNT ngừng hoạt động nhưng chưa hoàn thành thủ tục chấm dứt hiệu lực MST"
        "04" -> "NNT đang hoạt động (chưa đủ thủ tục cấp GCN ĐKT)"
        "05" -> "NNT tạm ngừng hoạt động, kinh doanh"
        "06" -> "NNT không hoạt động tại địa chỉ đã đăng ký"
        "07" -> "NNT đang chờ làm thủ tục phá sản"
        else -> ""
    }

    internal fun parseVietQrResponse(json: String, fallbackTaxCode: String): TaxBusinessInfo? {
        if (json.isBlank()) return null
        val code = extractJsonString(json, "code")
        if (code != "00") return null
        val dataObj = extractJsonObject(json, "data") ?: return null
        val name = extractJsonString(dataObj, "name").trim()
        val address = extractJsonString(dataObj, "address").trim()
        if (name.isBlank() && address.isBlank()) return null
        val id = extractJsonString(dataObj, "id").trim().ifBlank { fallbackTaxCode }
        val shortName = extractJsonString(dataObj, "shortName").trim()
        return TaxBusinessInfo(
            taxCode = id,
            name = name.take(140),
            address = address.take(220),
            shortName = shortName.take(80),
            sourceLabel = "VietQR"
        )
    }

    internal fun parseEsgooResponse(json: String, fallbackTaxCode: String): TaxBusinessInfo? {
        if (json.isBlank()) return null
        val errorCode = extractJsonInt(json, "error")
        if (errorCode != 0) return null
        val dataObj = extractJsonObject(json, "data") ?: return null
        val name = extractJsonString(dataObj, "ten").trim()
        val address = extractJsonString(dataObj, "dc").trim()
        if (name.isBlank() && address.isBlank()) return null
        val mst = extractJsonString(dataObj, "mst").trim().ifBlank { fallbackTaxCode }
        val representative = extractJsonString(dataObj, "daidien").trim()
        val status = extractJsonString(dataObj, "tinhtrang").trim()
        return TaxBusinessInfo(
            taxCode = mst,
            name = name.take(140),
            address = address.take(220),
            representative = representative.take(100),
            status = status.take(120),
            sourceLabel = "Dữ liệu TCT (Esgoo)"
        )
    }

    private fun firstNonBlank(vararg values: String): String =
        values.firstOrNull { it.isNotBlank() }?.trim().orEmpty()

    private fun extractJsonObject(json: String, key: String): String? {
        val keyIndex = findJsonKeyValueStart(json, key) ?: return null
        var i = keyIndex
        while (i < json.length && json[i].isWhitespace()) i++
        if (i >= json.length || json[i] != '{') return null
        var depth = 0
        var inQuotes = false
        var escaped = false
        val start = i
        while (i < json.length) {
            val c = json[i]
            if (escaped) {
                escaped = false
            } else if (c == '\\' && inQuotes) {
                escaped = true
            } else if (c == '"') {
                inQuotes = !inQuotes
            } else if (!inQuotes) {
                if (c == '{') depth++
                else if (c == '}') {
                    depth--
                    if (depth == 0) return json.substring(start, i + 1)
                }
            }
            i++
        }
        return null
    }

    private fun extractJsonString(json: String, key: String): String {
        val valueStart = findJsonKeyValueStart(json, key) ?: return ""
        var i = valueStart
        while (i < json.length && json[i].isWhitespace()) i++
        if (i >= json.length || json[i] != '"') return ""
        i++ // skip opening quote
        val sb = StringBuilder()
        while (i < json.length) {
            val c = json[i]
            if (c == '\\' && i + 1 < json.length) {
                val next = json[i + 1]
                when (next) {
                    '"' -> { sb.append('"'); i += 2 }
                    '\\' -> { sb.append('\\'); i += 2 }
                    '/' -> { sb.append('/'); i += 2 }
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    'u' -> {
                        if (i + 5 < json.length) {
                            val hex = json.substring(i + 2, i + 6)
                            val codePoint = hex.toIntOrNull(16)
                            if (codePoint != null) {
                                sb.append(codePoint.toChar())
                                i += 6
                            } else {
                                i += 2
                            }
                        } else {
                            i += 2
                        }
                    }
                    else -> { sb.append(next); i += 2 }
                }
            } else if (c == '"') {
                break
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    private fun extractJsonInt(json: String, key: String): Int? {
        val valueStart = findJsonKeyValueStart(json, key) ?: return null
        var i = valueStart
        while (i < json.length && json[i].isWhitespace()) i++
        if (i >= json.length) return null
        val start = i
        if (json[i] == '-') i++
        while (i < json.length && json[i].isDigit()) i++
        if (i == start) return null
        return json.substring(start, i).toIntOrNull()
    }

    private fun findJsonKeyValueStart(json: String, key: String): Int? {
        val target = "\"$key\""
        var inQuotes = false
        var escaped = false
        var i = 0
        while (i < json.length) {
            val c = json[i]
            if (escaped) {
                escaped = false
                i++
                continue
            }
            if (c == '\\' && inQuotes) {
                escaped = true
                i++
                continue
            }
            if (c == '"') {
                if (!inQuotes && json.startsWith(target, i)) {
                    var afterKey = i + target.length
                    while (afterKey < json.length && json[afterKey].isWhitespace()) afterKey++
                    if (afterKey < json.length && json[afterKey] == ':') {
                        return afterKey + 1
                    }
                }
                inQuotes = !inQuotes
            }
            i++
        }
        return null
    }
}
