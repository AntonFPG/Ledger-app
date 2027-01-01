package com.example.cloud

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType {
    CREATE, UPDATE, DELETE, LIST, GET, WRITE
}

data class FirestoreErrorInfo(
    val error: String,
    val operationType: OperationType,
    val path: String?,
    val userId: String?,
    val isAnonymous: Boolean?,
    val emailVerified: Boolean?,
    val providerIds: List<String>,
) {
    fun toJsonString(): String = JSONObject().apply {
        put("error", error)
        put("operationType", operationType.name)
        put("path", path ?: JSONObject.NULL)
        put("authInfo", JSONObject().apply {
            put("userId", userId ?: JSONObject.NULL)
            put("isAnonymous", isAnonymous ?: JSONObject.NULL)
            put("emailVerified", emailVerified ?: JSONObject.NULL)
            put("providerIds", JSONArray(providerIds))
        })
    }.toString()
}

fun handleFirestoreError(
    error: Throwable,
    operationType: OperationType,
    path: String?,
): Exception {
    val user = runCatching { Firebase.auth.currentUser }.getOrNull()
    val info = FirestoreErrorInfo(
        error = error.message ?: error.toString(),
        operationType = operationType,
        path = path,
        userId = user?.uid,
        isAnonymous = user?.isAnonymous,
        emailVerified = user?.isEmailVerified,
        providerIds = user?.providerData?.map { it.providerId } ?: emptyList(),
    )
    Log.e("FirestoreError", info.toJsonString())
    return when (error) {
        is Exception -> error
        else -> RuntimeException(error.message ?: "Firestore operation failed.", error)
    }
}
