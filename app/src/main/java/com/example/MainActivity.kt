package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.PadelWhatsAppBotEngine
import com.example.data.FirestorePadelRepository
import com.example.firebase.configureAppCheck
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.PendingAthleteRegistration
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.signOutUser
import com.example.ui.screens.PadelTeamScreen
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.PadelViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = DarkBackground
                ) {
                    AppContent()
                }
            }
        }
    }
}

@Composable
private fun AppContent() {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val authFlow = remember { Firebase.auth.authStateFlow() }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
    var pendingRegistration by remember { mutableStateOf<PendingAthleteRegistration?>(null) }

    if (currentUser == null) {
        AuthScreen(
            onPendingRegistration = { pendingRegistration = it },
            onAuthSuccess = {}
        )
    } else {
        val user = currentUser!!
        key(user.uid) {
            val viewModel: PadelViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        PadelViewModel(
                            repository = FirestorePadelRepository(appContext),
                            botEngine = PadelWhatsAppBotEngine(),
                            currentUserId = user.uid,
                            userEmail = user.email
                        )
                    }
                }
            )

            LaunchedEffect(user.uid, pendingRegistration) {
                val pending = pendingRegistration ?: return@LaunchedEffect
                viewModel.saveAthleteProfile(
                    fullName = pending.fullName,
                    whatsappPhone = pending.whatsappPhone,
                    category = pending.category,
                    emailOverride = pending.email,
                    onSuccess = {
                        pendingRegistration = null
                        Toast.makeText(
                            appContext,
                            "Conta criada e perfil guardado para ${pending.fullName}!",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onError = { err ->
                        pendingRegistration = null
                        Toast.makeText(appContext, err, Toast.LENGTH_LONG).show()
                    }
                )
            }

            PadelTeamScreen(
                viewModel = viewModel,
                userEmail = user.email,
                userDisplayName = user.displayName ?: user.phoneNumber,
                onSignOut = {
                    pendingRegistration = null
                    signOutUser(
                        credentialManager = credentialManager,
                        scope = scope
                    )
                }
            )
        }
    }
}
