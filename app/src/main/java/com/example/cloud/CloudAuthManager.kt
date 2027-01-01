package com.example.cloud

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

fun Context?.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

sealed interface CloudAuthResult {
    data class SignedIn(val user: FirebaseUser) : CloudAuthResult
    data object Cancelled : CloudAuthResult
    data class Error(val message: String) : CloudAuthResult
}

object CloudAuthManager {
    private const val TAG = "Auth"

    fun currentUser(): FirebaseUser? = runCatching { Firebase.auth.currentUser }.getOrNull()

    private fun resolveWebClientId(context: Context): String {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName,
        )
        if (resId == 0) return ""
        return runCatching { context.getString(resId) }.getOrNull().orEmpty()
    }

    suspend fun attemptAutoSignIn(context: Context): CloudAuthResult? {
        if (currentUser() != null) return null
        val activity = context.findActivity() ?: return null
        val credentialManager = CredentialManager.create(context)
        val serverClientId = resolveWebClientId(context)
        if (serverClientId.isBlank()) return null

        return try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setServerClientId(serverClientId)
                .setFilterByAuthorizedAccounts(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(
                request = request,
                context = activity,
            )
            exchangeGoogleCredential(result.credential)
        } catch (e: CancellationException) {
            throw e
        } catch (e: NoCredentialException) {
            Log.d(TAG, "No authorized Google account for silent sign-in: ${e.message}")
            null
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Silent Google Sign-In cancelled", e)
            null
        } catch (e: GetCredentialException) {
            Log.w(TAG, "Silent Google Sign-In unavailable", e)
            null
        } catch (e: Exception) {
            Log.w(TAG, "Silent Google Sign-In failed", e)
            null
        }
    }

    suspend fun signInWithGoogle(context: Context): CloudAuthResult {
        val activity = context.findActivity()
            ?: return CloudAuthResult.Error("Unable to find an active screen for Google Sign-In.")
        val hasFirebase = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)
        val serverClientId = resolveWebClientId(context)
        if (!hasFirebase || serverClientId.isBlank()) {
            return CloudAuthResult.Error(
                "Firebase config (app/google-services.json) is missing in this APK. Install from AI Studio or add GOOGLE_SERVICES_JSON in GitHub Secrets and rebuild."
            )
        }

        val credentialManager = CredentialManager.create(context)
        return try {
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
            val result = credentialManager.getCredential(
                request = request,
                context = activity,
            )
            exchangeGoogleCredential(result.credential)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In cancelled by user", e)
            CloudAuthResult.Cancelled
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google credential available", e)
            CloudAuthResult.Error(
                "No Google account available, or this APK's signing key SHA-1 isn't registered in Firebase."
            )
        } catch (e: GetCredentialException) {
            Log.e(TAG, "Google Sign-In credential error", e)
            CloudAuthResult.Error(e.errorMessage?.toString() ?: "Google Sign-In failed. Please try again.")
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            CloudAuthResult.Error(e.localizedMessage ?: "Google Sign-In failed. Please try again.")
        }
    }

    private suspend fun exchangeGoogleCredential(credential: androidx.credentials.Credential): CloudAuthResult {
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val authCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
            val authResult = Firebase.auth.signInWithCredential(authCredential).await()
            val user = authResult.user
                ?: return CloudAuthResult.Error("Google Sign-In succeeded without a user session.")
            return CloudAuthResult.SignedIn(user)
        }
        return CloudAuthResult.Error("Unsupported sign-in credential received.")
    }

    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            runCatching {
                Firebase.auth.signOut()
            }.onFailure { err ->
                Log.w(TAG, "Firebase sign-out warning", err)
            }
            runCatching {
                val credentialManager = CredentialManager.create(context)
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            }.onFailure { err ->
                Log.w(TAG, "Credential state clear warning", err)
            }
        }
    }
}
