package com.example.data.firebase

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

fun toVietnameseErrorMessage(exception: Throwable, fallback: String): String {
    val causes = generateSequence(exception) { it.cause }
    val firestoreEx = causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
    if (firestoreEx != null) {
        return when (firestoreEx.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Không có quyền truy cập dữ liệu. Vui lòng đăng nhập lại tài khoản Google."
            FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                "Không thể kết nối máy chủ dữ liệu. Vui lòng kiểm tra kết nối mạng."
            FirebaseFirestoreException.Code.NOT_FOUND ->
                "Không tìm thấy bản ghi dữ liệu yêu cầu."
            FirebaseFirestoreException.Code.INVALID_ARGUMENT ->
                "Dữ liệu nhập chưa hợp lệ. Vui lòng kiểm tra lại."
            else -> fallback
        }
    }
    if (exception is IllegalArgumentException || exception is IllegalStateException) {
        val msg = exception.message?.trim()
        if (!msg.isNullOrEmpty() && msg.any { it.code > 127 }) {
            return msg
        }
    }
    return fallback
}

