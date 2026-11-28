package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ai.GeminiAssistantService
import com.example.data.firebase.configureAppCheck
import com.example.data.repository.OrbitRepository
import com.example.data.repository.PreferencesRepository
import com.example.notifications.OrbitNotificationHelper
import com.example.ui.auth.AuthScreen
import com.example.ui.screens.MainScreen
import com.example.ui.theme.OrbitAITheme
import com.example.ui.viewmodel.OrbitViewModel
import com.example.ui.viewmodel.TaskViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)
        OrbitNotificationHelper.ensureChannels(this)
        enableEdgeToEdge()

        setContent {
            val context = LocalContext.current
            val prefsRepo = remember(context) { PreferencesRepository(context.applicationContext) }
            val prefs by prefsRepo.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = com.example.data.repository.OrbitPreferences()
            )

            OrbitAITheme(darkTheme = prefs.darkTheme) {
                OrbitAppRoot(preferencesRepository = prefsRepo)
            }
        }
    }
}

@Composable
private fun OrbitAppRoot(
    preferencesRepository: PreferencesRepository
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        val uid = user.uid
        key(uid) {
            val orbitViewModel: OrbitViewModel = viewModel(
                key = "orbit_$uid",
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        OrbitViewModel(
                            repository = OrbitRepository(db),
                            preferencesRepository = preferencesRepository,
                            aiService = GeminiAssistantService(),
                            currentUserId = uid
                        )
                    }
                }
            )
            val taskViewModel: TaskViewModel = viewModel(
                key = "tasks_$uid",
                factory = TaskViewModel.provideFactory(currentUserId = uid)
            )
            MainScreen(
                viewModel = orbitViewModel,
                taskViewModel = taskViewModel,
                userEmail = user.email,
                userName = user.displayName,
                onSignedOut = { currentUser = null }
            )
        }
    }
}
