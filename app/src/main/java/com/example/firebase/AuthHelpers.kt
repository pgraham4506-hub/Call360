package com.example.firebase

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

sealed interface SignInResult {
    data class Success(val user: FirebaseUser) : SignInResult
    data object Cancelled : SignInResult
    data object NoSavedCredential : SignInResult
    data class Error(val message: String) : SignInResult
}

class GoogleAuthManager(private val appContext: Context) {

    private val auth = Firebase.auth
    private val credentialManager = CredentialManager.create(appContext)

    val currentUser: FirebaseUser?
        get() = auth.currentUser

    val authStateFlow: Flow<FirebaseUser?> = callbackFlow {
        val listener = com.google.firebase.auth.FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    private fun webClientId(): String = appContext.getString(R.string.default_web_client_id)

    /**
     * Interactive Google Sign-In using a single GetSignInWithGoogleOption request.
     */
    suspend fun signInInteractive(context: Context): SignInResult {
        val activity = context.findActivity()
            ?: return SignInResult.Error("Unable to open sign-in screen. Please try again.")
        return try {
            val googleOption = GetSignInWithGoogleOption.Builder(webClientId())
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleOption)
                .build()
            val result = credentialManager.getCredential(activity, request)
            handleCredential(result.credential)
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Interactive Google Sign-In cancelled: ${e.message}", e)
            SignInResult.Cancelled
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Interactive Google Sign-In failed: ${e.message}", e)
            SignInResult.Error("Could not sign in right now. Please check your connection and try again.")
        }
    }

    /**
     * Silent returning-user sign-in using a separate single GetGoogleIdOption request.
     */
    suspend fun trySilentSignIn(context: Context): SignInResult {
        if (auth.currentUser != null) return SignInResult.Success(auth.currentUser!!)
        val activity = context.findActivity() ?: return SignInResult.NoSavedCredential
        return try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setAutoSelectEnabled(true)
                .setServerClientId(webClientId())
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(activity, request)
            handleCredential(result.credential)
        } catch (e: NoCredentialException) {
            SignInResult.NoSavedCredential
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Silent Google Sign-In skipped/cancelled: ${e.message}")
            SignInResult.Cancelled
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Auth", "Silent Google Sign-In unavailable: ${e.message}")
            SignInResult.NoSavedCredential
        }
    }

    private suspend fun handleCredential(credential: androidx.credentials.Credential): SignInResult {
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleToken = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCredential = GoogleAuthProvider.getCredential(googleToken.idToken, null)
            val authResult = auth.signInWithCredential(firebaseCredential).await()
            val user = authResult.user
                ?: return SignInResult.Error("Sign-in succeeded, but no user profile was returned.")
            return SignInResult.Success(user)
        }
        return SignInResult.Error("Unsupported sign-in method returned.")
    }

    suspend fun signOut() {
        withContext(NonCancellable) {
            runCatching {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            }.onFailure { e ->
                Log.w("Auth", "Failed clearing credential state: ${e.message}")
            }
            auth.signOut()
        }
    }
}
