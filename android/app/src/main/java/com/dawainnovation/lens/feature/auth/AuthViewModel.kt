package com.dawainnovation.lens.feature.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dawainnovation.lens.BuildConfig
import com.dawainnovation.lens.core.data.prefs.AppPreferences
import com.dawainnovation.lens.core.data.prefs.StorageMode
import com.dawainnovation.lens.core.data.repository.DawaRepository
import com.dawainnovation.lens.core.data.repository.ScheduleLogic
import com.dawainnovation.lens.core.di.FirebaseClients
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.SetOptions
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

enum class AuthStage { FORM, FORGOT_PASSWORD, AWAITING_VERIFICATION }

data class AuthUiState(
    val isLogin: Boolean = true,
    val stage: AuthStage = AuthStage.FORM,
    val name: String = "",
    val email: String = "",
    val password: String = "",
    val showPassword: Boolean = false,
    val loading: Boolean = false,
    val resending: Boolean = false,
    val bannerMessage: String? = null,
    val isErrorBanner: Boolean = false,
    val switchToSignupPrompt: Boolean = false,
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val firebaseClients: FirebaseClients,
    private val repository: DawaRepository,
    private val prefs: AppPreferences,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    val prefsFlow = repository.prefsFlow
    val userProfile = repository.userProfile

    fun setIsLogin(login: Boolean) = _uiState.update {
        it.copy(isLogin = login, bannerMessage = null, switchToSignupPrompt = false)
    }

    fun setStage(stage: AuthStage) = _uiState.update { it.copy(stage = stage, bannerMessage = null) }
    fun onNameChange(v: String) = _uiState.update { it.copy(name = v, bannerMessage = null) }
    fun onEmailChange(v: String) = _uiState.update { it.copy(email = v, bannerMessage = null) }
    fun onPasswordChange(v: String) = _uiState.update { it.copy(password = v, bannerMessage = null) }
    fun toggleShowPassword() = _uiState.update { it.copy(showPassword = !it.showPassword) }
    fun dismissBanner() = _uiState.update { it.copy(bannerMessage = null, switchToSignupPrompt = false) }

    fun setRememberMe(remember: Boolean) {
        viewModelScope.launch { prefs.setRememberMe(remember) }
    }

    fun finishWelcome(onDone: () -> Unit) {
        viewModelScope.launch {
            repository.setHasSeenWelcome(true)
            onDone()
        }
    }

    fun continueLocalOnly(onEnteredLocal: () -> Unit) {
        viewModelScope.launch {
            repository.setHasSeenWelcome(true)
            repository.switchStorageMode(StorageMode.LOCAL)
            onEnteredLocal()
        }
    }

    fun submitForm(onAuthenticated: (needsOnboarding: Boolean) -> Unit) {
        val state = _uiState.value
        val emailTrim = state.email.trim()
        val passTrim = state.password

        if (state.stage == AuthStage.FORGOT_PASSWORD) {
            sendPasswordReset()
            return
        }

        if (emailTrim.isEmpty() || passTrim.isEmpty()) {
            showError("Please fill in all required fields.")
            return
        }
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(emailTrim).matches()) {
            showError("Please enter a valid email address.")
            return
        }
        if (!state.isLogin && state.name.trim().isEmpty()) {
            showError("Please enter your full name to create an account.")
            return
        }

        val auth = firebaseClients.auth
        val firestore = firebaseClients.firestore
        if (auth == null || firestore == null) {
            showError(CLOUD_UNAVAILABLE_MESSAGE)
            return
        }

        _uiState.update { it.copy(loading = true, bannerMessage = null) }
        viewModelScope.launch {
            try {
                if (state.isLogin) {
                    val cred = auth.signInWithEmailAndPassword(emailTrim, passTrim).await()
                    val user = cred.user
                    if (user != null && !user.isEmailVerified) {
                        _uiState.update {
                            it.copy(
                                loading = false,
                                stage = AuthStage.AWAITING_VERIFICATION,
                                bannerMessage = "Please verify your email before signing in.",
                                isErrorBanner = false,
                            )
                        }
                    } else if (user != null) {
                        val snap = runCatching {
                            firestore.collection("users").document(user.uid).get().await()
                        }.getOrNull()
                        val localProfile = repository.userProfile.value
                        val hasLocalProfile = !localProfile?.dateOfBirth.isNullOrBlank() && !localProfile?.gender.isNullOrBlank()
                        val needsOnboarding = if (snap == null) {
                            !hasLocalProfile
                        } else {
                            !snap.exists() ||
                                snap.getString("dateOfBirth").isNullOrBlank() ||
                                snap.getString("gender").isNullOrBlank()
                        }
                        _uiState.update { it.copy(loading = false) }
                        onAuthenticated(needsOnboarding)
                    }
                } else {
                    val cred = auth.createUserWithEmailAndPassword(emailTrim, passTrim).await()
                    val user = cred.user ?: throw IllegalStateException("Account creation failed")
                    firestore.collection("users").document(user.uid)
                        .set(
                            mapOf(
                                "id" to user.uid,
                                "name" to state.name.trim(),
                                "email" to emailTrim,
                                "createdAt" to ScheduleLogic.nowIso(),
                            ),
                            SetOptions.merge(),
                        )
                        .await()
                    runCatching { user.sendEmailVerification().await() }
                    _uiState.update {
                        it.copy(
                            loading = false,
                            stage = AuthStage.AWAITING_VERIFICATION,
                            bannerMessage = "Verification link sent to $emailTrim.",
                            isErrorBanner = false,
                        )
                    }
                }
            } catch (e: Exception) {
                val (msg, promptSignup) = when (e) {
                    is FirebaseAuthInvalidUserException ->
                        "No account found with this email. Switch to Create Account?" to true
                    is FirebaseAuthInvalidCredentialsException ->
                        "Incorrect email or password. Please check and try again." to false
                    is FirebaseAuthUserCollisionException -> {
                        _uiState.update { it.copy(isLogin = true) }
                        "This email is already registered. Please sign in." to false
                    }
                    else -> (e.localizedMessage ?: "Authentication failed. Check your connection.") to false
                }
                _uiState.update {
                    it.copy(
                        loading = false,
                        bannerMessage = msg,
                        isErrorBanner = true,
                        switchToSignupPrompt = promptSignup,
                    )
                }
            }
        }
    }

    fun sendPasswordReset() {
        val auth = firebaseClients.auth ?: run {
            showError(CLOUD_UNAVAILABLE_MESSAGE)
            return
        }
        val emailTrim = _uiState.value.email.trim()
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(emailTrim).matches()) {
            showError("Enter your registered email address first.")
            return
        }
        _uiState.update { it.copy(loading = true, bannerMessage = null) }
        viewModelScope.launch {
            runCatching { auth.sendPasswordResetEmail(emailTrim).await() }
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            loading = false,
                            stage = AuthStage.FORM,
                            bannerMessage = "Password reset instructions sent to $emailTrim.",
                            isErrorBanner = false,
                        )
                    }
                }
                .onFailure { e -> showError(e.localizedMessage ?: "Could not send reset email.") }
        }
    }

    fun resendVerification() {
        val auth = firebaseClients.auth ?: run {
            showError(CLOUD_UNAVAILABLE_MESSAGE)
            return
        }
        val user = auth.currentUser ?: return
        _uiState.update { it.copy(resending = true) }
        viewModelScope.launch {
            runCatching { user.sendEmailVerification().await() }
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            resending = false,
                            bannerMessage = "Fresh verification link sent to your inbox.",
                            isErrorBanner = false,
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            resending = false,
                            bannerMessage = e.localizedMessage ?: "Unable to resend verification email.",
                            isErrorBanner = true,
                        )
                    }
                }
        }
    }

    fun checkEmailVerified(onVerified: (needsOnboarding: Boolean) -> Unit) {
        val auth = firebaseClients.auth
        val firestore = firebaseClients.firestore
        if (auth == null || firestore == null) {
            showError(CLOUD_UNAVAILABLE_MESSAGE)
            return
        }
        _uiState.update { it.copy(loading = true) }
        viewModelScope.launch {
            runCatching { auth.currentUser?.reload()?.await() }
            val user = auth.currentUser
            if (user?.isEmailVerified == true) {
                repository.refreshAuthUser()
                val snap = runCatching { firestore.collection("users").document(user.uid).get().await() }.getOrNull()
                val needsOnboarding = snap == null || !snap.exists() ||
                    snap.getString("dateOfBirth").isNullOrBlank() ||
                    snap.getString("gender").isNullOrBlank()
                _uiState.update { it.copy(loading = false) }
                onVerified(needsOnboarding)
            } else {
                showError("Email not verified yet. Tap the link in your inbox, then try again.")
            }
        }
    }

    fun signInWithGoogle(activityContext: Context, onAuthenticated: (needsOnboarding: Boolean) -> Unit) {
        val auth = firebaseClients.auth
        val firestore = firebaseClients.firestore
        if (auth == null || firestore == null) {
            showError(CLOUD_UNAVAILABLE_MESSAGE)
            return
        }
        _uiState.update { it.copy(loading = true, bannerMessage = null) }
        viewModelScope.launch {
            try {
                val credentialManager = CredentialManager.create(activityContext)
                val googleIdOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
                    .setAutoSelectEnabled(false)
                    .build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()
                val result = credentialManager.getCredential(activityContext, request)
                val cred = result.credential
                if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    val firebaseCred = GoogleAuthProvider.getCredential(googleToken, null)
                    val authRes = auth.signInWithCredential(firebaseCred).await()
                    val user = authRes.user ?: throw IllegalStateException("Google sign-in failed")

                    firestore.collection("users").document(user.uid)
                        .set(
                            mapOf(
                                "id" to user.uid,
                                "name" to (user.displayName ?: "User"),
                                "email" to user.email,
                                "photoURL" to user.photoUrl?.toString(),
                                "lastLogin" to ScheduleLogic.nowIso(),
                            ).filterValues { it != null },
                            SetOptions.merge(),
                        )
                        .await()

                    val snap = runCatching { firestore.collection("users").document(user.uid).get().await() }.getOrNull()
                    val needsOnboarding = snap == null || !snap.exists() ||
                        snap.getString("dateOfBirth").isNullOrBlank() ||
                        snap.getString("gender").isNullOrBlank()
                    _uiState.update { it.copy(loading = false) }
                    onAuthenticated(needsOnboarding)
                } else {
                    showError("Unsupported Google credential returned.")
                }
            } catch (e: Exception) {
                showError(e.localizedMessage ?: "Google Sign-In was cancelled or unavailable.")
            }
        }
    }

    fun submitOnboarding(name: String, dob: String, gender: String, onDone: () -> Unit) {
        if (name.isBlank() || dob.isBlank() || gender.isBlank()) {
            showError("Please fill in your full name, date of birth, and biological sex.")
            return
        }
        _uiState.update { it.copy(loading = true, bannerMessage = null) }
        viewModelScope.launch {
            runCatching { repository.completeOnboarding(name, dob, gender) }
                .onSuccess {
                    _uiState.update { it.copy(loading = false) }
                    onDone()
                }
                .onFailure { e -> showError(e.localizedMessage ?: "Failed to save profile.") }
        }
    }

    private fun showError(msg: String) {
        _uiState.update { it.copy(loading = false, bannerMessage = msg, isErrorBanner = true) }
    }

    private companion object {
        const val CLOUD_UNAVAILABLE_MESSAGE =
            "Cloud sign-in is unavailable in this build. Tap 'Continue Offline (Local Mode)' to use Dawa Lens."
    }
}
