package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.attemptAutoSignIn
import com.example.auth.authStateFlow
import com.example.auth.signOutUser
import com.example.data.StudentRepository
import com.example.ui.StudentProfileUiState
import com.example.ui.StudentSessionViewModel
import com.example.ui.auth.StudentAuthScreen
import com.example.ui.auth.StudentRegistrationScreen
import com.example.ui.dashboard.DashboardShell
import com.example.ui.theme.SmartEducationTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SmartEducationTheme {
                SmartEducationApp()
            }
        }
    }
}

@Composable
fun SmartEducationApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth = remember { Firebase.auth }
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    LaunchedEffect(Unit) {
        if (auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        StudentAuthScreen(
            onAuthSuccess = {}
        )
    } else {
        key(user.uid) {
            val sessionViewModel: StudentSessionViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        StudentSessionViewModel(
                            repository = StudentRepository(db, auth),
                            currentUserId = user.uid
                        )
                    }
                }
            )

            val profileState by sessionViewModel.profileState.collectAsStateWithLifecycle()
            val isSubmitting by sessionViewModel.isSubmitting.collectAsStateWithLifecycle()
            val statusBanner by sessionViewModel.statusBanner.collectAsStateWithLifecycle()

            val handleSignOut: () -> Unit = {
                signOutUser(
                    credentialManager = credentialManager,
                    scope = scope
                )
            }

            when (val state = profileState) {
                is StudentProfileUiState.Loading -> {
                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        contentWindowInsets = WindowInsets.safeDrawing
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = "Opening your Smart Education workspace...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                is StudentProfileUiState.NeedsRegistration -> {
                    StudentRegistrationScreen(
                        uid = user.uid,
                        defaultName = user.displayName.orEmpty(),
                        verifiedEmail = user.email.orEmpty(),
                        isSubmitting = isSubmitting,
                        errorMessage = statusBanner,
                        onCompleteRegistration = { fullName, email, studentCode, program, grade, goal, starter ->
                            sessionViewModel.registerStudent(
                                fullName = fullName,
                                email = email,
                                studentCode = studentCode,
                                academicProgram = program,
                                gradeLevel = grade,
                                dailyGoalMinutes = goal,
                                includeStarterCurriculum = starter
                            )
                        },
                        onSwitchAccount = handleSignOut
                    )
                }

                is StudentProfileUiState.Registered -> {
                    DashboardShell(
                        profile = state.profile,
                        viewModel = sessionViewModel,
                        onSignOut = handleSignOut
                    )
                }

                is StudentProfileUiState.Error -> {
                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        contentWindowInsets = WindowInsets.safeDrawing
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Unable to connect to your student record",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Button(onClick = handleSignOut) {
                                    Text("Switch Google Account")
                                }
                                OutlinedButton(onClick = { sessionViewModel.clearStatusBanner() }) {
                                    Text("Dismiss")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
