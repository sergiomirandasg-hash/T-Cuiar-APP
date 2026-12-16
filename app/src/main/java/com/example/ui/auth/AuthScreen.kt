package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import android.util.Patterns
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.*
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

private const val TAG = "Auth"
private const val AUTH_PREFS = "padel_auth_prefs"
private const val KEY_REMEMBER_ME = "remember_me"

private enum class LoginMethod {
    GOOGLE,
    PHONE
}

data class PendingAthleteRegistration(
    val fullName: String,
    val email: String,
    val whatsappPhone: String,
    val category: String
)

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

private tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun normalizeE164Phone(rawInput: String): String? {
    val cleaned = rawInput.trim().replace(Regex("[\\s\\-().]"), "")
    if (cleaned.isEmpty()) return null
    val withPlus = if (cleaned.startsWith("+")) {
        cleaned
    } else if (cleaned.startsWith("00") && cleaned.length > 4) {
        "+${cleaned.drop(2)}"
    } else if (cleaned.length == 9 && cleaned.all { it.isDigit() }) {
        "+244$cleaned"
    } else if (cleaned.all { it.isDigit() } && cleaned.length >= 10) {
        "+$cleaned"
    } else {
        return null
    }
    val digits = withPlus.drop(1)
    return if (digits.length in 8..15 && digits.all { it.isDigit() }) withPlus else null
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Não foi possível iniciar o Google Sign-In sem um Activity context.")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Configuração Google Sign-In em falta: default_web_client_id.")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Tipo de credencial inesperado.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Falha na autenticação Google.")
        }
    }
}

private fun startPhoneNumberVerification(
    context: Context,
    phoneE164: String,
    resendToken: PhoneAuthProvider.ForceResendingToken?,
    scope: CoroutineScope,
    onCodeSent: (verificationId: String, token: PhoneAuthProvider.ForceResendingToken) -> Unit,
    onAutoSignedIn: () -> Unit,
    onError: (String) -> Unit
) {
    val activity = context.findActivity() ?: run {
        onError("Não foi possível iniciar a verificação por telemóvel sem um Activity context.")
        return
    }

    val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
        override fun onVerificationCompleted(credential: PhoneAuthCredential) {
            scope.launch {
                try {
                    Firebase.auth.signInWithCredential(credential).await()
                    onAutoSignedIn()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Phone auto sign-in failed", e)
                    onError(e.localizedMessage ?: "Falha ao autenticar com o telemóvel.")
                }
            }
        }

        override fun onVerificationFailed(e: FirebaseException) {
            Log.e(TAG, "Phone verification failed", e)
            val msg = if (e is FirebaseAuthException && e.errorCode == "ERROR_OPERATION_NOT_ALLOWED") {
                "Autenticação por telemóvel não está ativa no Firebase Console (Authentication -> Sign-in method -> Phone)."
            } else {
                e.localizedMessage ?: "Falha ao enviar código SMS para $phoneE164."
            }
            onError(msg)
        }

        override fun onCodeSent(
            verificationId: String,
            token: PhoneAuthProvider.ForceResendingToken
        ) {
            onCodeSent(verificationId, token)
        }
    }

    val builder = PhoneAuthOptions.newBuilder(Firebase.auth)
        .setPhoneNumber(phoneE164)
        .setTimeout(60L, TimeUnit.SECONDS)
        .setActivity(activity)
        .setCallbacks(callbacks)

    if (resendToken != null) {
        builder.setForceResendingToken(resendToken)
    }

    PhoneAuthProvider.verifyPhoneNumber(builder.build())
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

@Composable
fun AuthScreen(
    onPendingRegistration: (PendingAthleteRegistration?) -> Unit = {},
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val prefs = remember { context.getSharedPreferences(AUTH_PREFS, Context.MODE_PRIVATE) }

    var isRegisterMode by rememberSaveable { mutableStateOf(false) }
    var loginMethodName by rememberSaveable { mutableStateOf(LoginMethod.GOOGLE.name) }
    val loginMethod = remember(loginMethodName) { LoginMethod.valueOf(loginMethodName) }
    var rememberMe by remember { mutableStateOf(prefs.getBoolean(KEY_REMEMBER_ME, true)) }

    // Phone login state (saved across configuration changes so SMS OTP stays resumable)
    var loginPhoneInput by rememberSaveable { mutableStateOf("") }
    var smsCodeInput by rememberSaveable { mutableStateOf("") }
    var verificationId by rememberSaveable { mutableStateOf<String?>(null) }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    var verifiedPhoneE164 by rememberSaveable { mutableStateOf<String?>(null) }

    // Simplified registration state
    var fullName by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var regPhone by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("Masculino") }

    var isLoading by remember { mutableStateOf(false) }
    var isCheckingAuto by remember { mutableStateOf(rememberMe) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (rememberMe) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    isCheckingAuto = false
                    onAuthSuccess()
                },
                onUnauthenticated = {
                    isCheckingAuto = false
                },
                scope = scope
            )
        } else {
            isCheckingAuto = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(DarkSurface, DarkBackground, DarkBackground)
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Compact App Brand Header
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(DarkSurface)
                        .border(1.dp, PadelLime.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = R.drawable.img_logo,
                        contentDescription = "Tá Cuiar Padel Team Logo",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(14.dp)),
                        contentScale = ContentScale.Fit
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "TÁ CUIAR",
                        style = Typography.titleLarge.copy(letterSpacing = 1.6.sp, fontWeight = FontWeight.Black),
                        color = WarmWhite
                    )
                    Text(
                        text = "PADEL TEAM",
                        style = Typography.labelMedium.copy(letterSpacing = 2.6.sp, fontWeight = FontWeight.Bold),
                        color = PadelLime
                    )
                }
                Text(
                    text = if (isRegisterMode) "Criar Conta de Atleta" else "Missa de Sábado 🎾",
                    style = Typography.headlineMedium.copy(fontSize = 22.sp, fontWeight = FontWeight.Black),
                    color = WarmWhite,
                    textAlign = TextAlign.Center
                )
            }

            // Segmented Toggle matching screenshot layout (Google | Telemóvel on Login, or back to Login on Register)
            if (!isRegisterMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(DarkSurface)
                        .border(1.dp, SoftGray.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AuthSegmentTab(
                        label = "E-mail",
                        selected = loginMethod == LoginMethod.GOOGLE,
                        onClick = {
                            loginMethodName = LoginMethod.GOOGLE.name
                            errorMessage = null
                            statusMessage = null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("auth_tab_google")
                    )
                    AuthSegmentTab(
                        label = "Telemóvel",
                        selected = loginMethod == LoginMethod.PHONE,
                        onClick = {
                            loginMethodName = LoginMethod.PHONE.name
                            errorMessage = null
                            statusMessage = null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("auth_tab_phone")
                    )
                }
            }

            AnimatedContent(
                targetState = Pair(isRegisterMode, loginMethod),
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "AuthScreenContent"
            ) { (registerMode, method) ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!registerMode && method == LoginMethod.GOOGLE) {
                        // GOOGLE LOGIN VIEW
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "E-mail",
                                style = Typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = WarmWhite
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(DarkSurface)
                                    .border(1.dp, SoftGray.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 14.dp, vertical = 15.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Email,
                                    contentDescription = null,
                                    tint = SoftGray,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Iniciar sessão com o teu e-mail Google",
                                    style = Typography.bodyLarge,
                                    color = WarmWhite,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Autenticação por E-mail ativa",
                                    tint = PadelLime,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Sincronização Cloud",
                                style = Typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = WarmWhite
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(DarkSurface)
                                    .border(1.dp, SoftGray.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    tint = ElectricTeal,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Inscrições de sábado, sorteios e perfil sincronizados.",
                                    style = Typography.bodyMedium,
                                    color = SoftGray
                                )
                            }
                        }
                    } else if (!registerMode && method == LoginMethod.PHONE) {
                        // PHONE NUMBER LOGIN VIEW (Firebase Phone Auth SMS OTP)
                        LabeledRoundedInput(
                            label = "Telemóvel",
                            value = loginPhoneInput,
                            onValueChange = {
                                loginPhoneInput = it
                                if (verificationId != null) {
                                    verificationId = null
                                    smsCodeInput = ""
                                    statusMessage = null
                                }
                            },
                            placeholder = "Ex: +244 923 423 061 ou 923423061",
                            leadingIcon = Icons.Default.Phone,
                            keyboardType = KeyboardType.Phone,
                            enabled = !isLoading,
                            testTag = "login_phone_input"
                        )

                        if (verificationId != null) {
                            LabeledRoundedInput(
                                label = "Código de Verificação (SMS)",
                                value = smsCodeInput,
                                onValueChange = { input ->
                                    smsCodeInput = input.filter { it.isDigit() }.take(6)
                                },
                                placeholder = "Digite o código de 6 dígitos",
                                leadingIcon = Icons.Default.Lock,
                                keyboardType = KeyboardType.NumberPassword,
                                enabled = !isLoading,
                                testTag = "login_sms_code_input"
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Alterar número",
                                    style = Typography.bodyMedium,
                                    color = SoftGray,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = !isLoading) {
                                            verificationId = null
                                            smsCodeInput = ""
                                            statusMessage = null
                                            errorMessage = null
                                        }
                                        .padding(horizontal = 6.dp, vertical = 8.dp)
                                )
                                Text(
                                    text = "Reenviar código",
                                    style = Typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = PadelLime,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = !isLoading && verifiedPhoneE164 != null) {
                                            val targetPhone = verifiedPhoneE164 ?: return@clickable
                                            errorMessage = null
                                            isLoading = true
                                            startPhoneNumberVerification(
                                                context = context,
                                                phoneE164 = targetPhone,
                                                resendToken = resendToken,
                                                scope = scope,
                                                onCodeSent = { verId, token ->
                                                    verificationId = verId
                                                    resendToken = token
                                                    isLoading = false
                                                    statusMessage = "Novo código SMS enviado para $targetPhone."
                                                },
                                                onAutoSignedIn = {
                                                    isLoading = false
                                                    onAuthSuccess()
                                                },
                                                onError = { msg ->
                                                    isLoading = false
                                                    errorMessage = msg
                                                }
                                            )
                                        }
                                        .padding(horizontal = 6.dp, vertical = 8.dp)
                                        .testTag("resend_sms_code_btn")
                                )
                            }
                        } else {
                            Text(
                                text = "Vais receber um código de verificação por SMS neste número para entrar.",
                                style = Typography.bodyMedium,
                                color = SoftGray
                            )
                        }
                    } else {
                        // SIMPLIFIED REGISTRATION VIEW
                        LabeledRoundedInput(
                            label = "Nome Completo",
                            value = fullName,
                            onValueChange = { fullName = it },
                            placeholder = "Digite seu nome completo",
                            leadingIcon = Icons.Default.Person,
                            keyboardType = KeyboardType.Text,
                            enabled = !isLoading,
                            testTag = "reg_full_name_input"
                        )

                        LabeledRoundedInput(
                            label = "E-mail",
                            value = email,
                            onValueChange = { email = it },
                            placeholder = "Digite seu e-mail",
                            leadingIcon = Icons.Default.Email,
                            keyboardType = KeyboardType.Email,
                            enabled = !isLoading,
                            testTag = "reg_email_input"
                        )

                        LabeledRoundedInput(
                            label = "Telemóvel / WhatsApp",
                            value = regPhone,
                            onValueChange = { regPhone = it },
                            placeholder = "Digite seu WhatsApp (ex: 923423061)",
                            leadingIcon = Icons.Default.Phone,
                            keyboardType = KeyboardType.Phone,
                            enabled = !isLoading,
                            testTag = "reg_phone_input"
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Categoria",
                                style = Typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = WarmWhite
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                listOf("Masculino", "Feminino").forEach { cat ->
                                    val selected = category == cat
                                    val catColor = if (cat == "Feminino") CategoryPink else CategoryBlue
                                    FilterChip(
                                        selected = selected,
                                        onClick = { category = cat },
                                        label = {
                                            Text(
                                                text = if (cat == "Masculino") "Masculino ♂" else "Feminino ♀",
                                                style = Typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                color = if (selected) DarkBackground else catColor,
                                                modifier = Modifier.fillMaxWidth(),
                                                textAlign = TextAlign.Center
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = catColor,
                                            containerColor = DarkSurface
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = selected,
                                            borderColor = if (selected) catColor else catColor.copy(alpha = 0.45f),
                                            selectedBorderColor = catColor
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("reg_category_${cat.lowercase()}")
                                    )
                                }
                            }
                        }
                    }

                    // Remember Me row on Login screen
                    if (!registerMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        val next = !rememberMe
                                        rememberMe = next
                                        prefs.edit().putBoolean(KEY_REMEMBER_ME, next).apply()
                                    }
                                    .padding(end = 8.dp)
                                    .testTag("remember_me_row"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = rememberMe,
                                    onCheckedChange = { checked ->
                                        rememberMe = checked
                                        prefs.edit().putBoolean(KEY_REMEMBER_ME, checked).apply()
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = PadelLime,
                                        uncheckedColor = SoftGray,
                                        checkmarkColor = DarkBackground
                                    )
                                )
                                Text(
                                    text = "Lembrar-me",
                                    style = Typography.bodyMedium,
                                    color = WarmWhite
                                )
                            }

                            if (method == LoginMethod.GOOGLE) {
                                Text(
                                    text = "Usar telemóvel?",
                                    style = Typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = ElectricTeal,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            loginMethodName = LoginMethod.PHONE.name
                                            errorMessage = null
                                        }
                                        .padding(horizontal = 8.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }

                    if (statusMessage != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ElectricTeal.copy(alpha = 0.14f))
                                .border(1.dp, ElectricTeal.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = statusMessage!!,
                                style = Typography.bodyMedium,
                                color = ElectricTeal
                            )
                        }
                    }

                    if (errorMessage != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(CoralFine.copy(alpha = 0.15f))
                                .border(1.dp, CoralFine.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = errorMessage!!,
                                style = Typography.bodyMedium,
                                color = CoralFine
                            )
                        }
                    }

                    // Primary Action Button
                    Button(
                        onClick = {
                            errorMessage = null
                            statusMessage = null
                            if (!registerMode && method == LoginMethod.PHONE) {
                                val activeVerId = verificationId
                                if (activeVerId == null) {
                                    val e164 = normalizeE164Phone(loginPhoneInput)
                                    if (e164 == null) {
                                        errorMessage = "Introduz um número de telemóvel válido (ex: 923423061 ou +244923423061)."
                                        return@Button
                                    }
                                    onPendingRegistration(null)
                                    isLoading = true
                                    verifiedPhoneE164 = e164
                                    startPhoneNumberVerification(
                                        context = context,
                                        phoneE164 = e164,
                                        resendToken = null,
                                        scope = scope,
                                        onCodeSent = { verId, token ->
                                            verificationId = verId
                                            resendToken = token
                                            isLoading = false
                                            statusMessage = "Código SMS enviado para $e164."
                                        },
                                        onAutoSignedIn = {
                                            isLoading = false
                                            onAuthSuccess()
                                        },
                                        onError = { msg ->
                                            isLoading = false
                                            errorMessage = msg
                                        }
                                    )
                                } else {
                                    val code = smsCodeInput.trim()
                                    if (code.length < 6) {
                                        errorMessage = "Introduz o código de 6 dígitos enviado por SMS."
                                        return@Button
                                    }
                                    isLoading = true
                                    scope.launch {
                                        try {
                                            val cred = PhoneAuthProvider.getCredential(activeVerId, code)
                                            Firebase.auth.signInWithCredential(cred).await()
                                            isLoading = false
                                            onAuthSuccess()
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            isLoading = false
                                            errorMessage = e.localizedMessage ?: "Código SMS inválido ou expirado."
                                        }
                                    }
                                }
                            } else {
                                if (registerMode) {
                                    val trimmedName = fullName.trim()
                                    val trimmedEmail = email.trim()
                                    val trimmedPhone = regPhone.trim()
                                    when {
                                        trimmedName.length < 2 -> {
                                            errorMessage = "Introduz o teu nome completo (mínimo 2 caracteres)."
                                            return@Button
                                        }
                                        trimmedEmail.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches() -> {
                                            errorMessage = "Introduz um endereço de e-mail válido."
                                            return@Button
                                        }
                                        trimmedPhone.length < 6 -> {
                                            errorMessage = "Introduz um número de WhatsApp válido (mínimo 6 dígitos)."
                                            return@Button
                                        }
                                    }
                                    onPendingRegistration(
                                        PendingAthleteRegistration(
                                            fullName = trimmedName,
                                            email = trimmedEmail,
                                            whatsappPhone = trimmedPhone,
                                            category = category
                                        )
                                    )
                                } else {
                                    onPendingRegistration(null)
                                }

                                isLoading = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isLoading = false
                                        onAuthSuccess()
                                    },
                                    onAuthError = { msg ->
                                        isLoading = false
                                        onPendingRegistration(null)
                                        errorMessage = msg
                                    },
                                    scope = scope,
                                    onAuthCancelled = {
                                        isLoading = false
                                        onPendingRegistration(null)
                                    }
                                )
                            }
                        },
                        enabled = !isLoading && !isCheckingAuto,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PadelLime,
                            contentColor = DarkBackground,
                            disabledContainerColor = PadelLime.copy(alpha = 0.6f),
                            disabledContentColor = DarkBackground
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag(
                                if (!registerMode && method == LoginMethod.PHONE) {
                                    "phone_sign_in_btn"
                                } else {
                                    "google_sign_in_btn"
                                }
                            )
                    ) {
                        if (isLoading || isCheckingAuto) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = DarkBackground,
                                strokeWidth = 2.5.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (isCheckingAuto) "A verificar sessão..." else "A autenticar...",
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            val buttonLabel = when {
                                registerMode -> "Criar Conta com E-mail"
                                method == LoginMethod.PHONE && verificationId == null -> "Enviar Código SMS"
                                method == LoginMethod.PHONE -> "Verificar e Entrar"
                                else -> "Entrar com E-mail"
                            }
                            Text(
                                text = buttonLabel,
                                fontWeight = FontWeight.Black,
                                fontSize = 15.sp
                            )
                        }
                    }

                    // Bottom Footer Link matching screenshot
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (registerMode) "Já tem conta?" else "Ainda não tem conta?",
                            style = Typography.bodyMedium,
                            color = SoftGray
                        )
                        Text(
                            text = if (registerMode) "Entrar" else "Criar conta",
                            style = Typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = PadelLime,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    isRegisterMode = !registerMode
                                    errorMessage = null
                                    statusMessage = null
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp)
                                .testTag("auth_footer_switch_btn")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthSegmentTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) DarkCardSurface else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = Typography.bodyLarge.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 14.sp
            ),
            color = if (selected) PadelLime else SoftGray
        )
    }
}

@Composable
private fun LabeledRoundedInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingIcon: ImageVector,
    keyboardType: KeyboardType,
    enabled: Boolean = true,
    testTag: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = Typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = WarmWhite
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            placeholder = {
                Text(
                    text = placeholder,
                    style = Typography.bodyLarge,
                    color = SoftGray.copy(alpha = 0.75f)
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = SoftGray,
                    modifier = Modifier.size(20.dp)
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = WarmWhite,
                unfocusedTextColor = WarmWhite,
                disabledTextColor = SoftGray,
                focusedContainerColor = DarkSurface,
                unfocusedContainerColor = DarkSurface,
                disabledContainerColor = DarkSurface.copy(alpha = 0.7f),
                focusedBorderColor = PadelLime,
                unfocusedBorderColor = SoftGray.copy(alpha = 0.25f),
                cursorColor = PadelLime
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}
