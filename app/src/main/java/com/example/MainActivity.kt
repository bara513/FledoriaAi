package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.GeminiTtsPlayer
import com.example.ai.MunjizAiService
import com.example.data.MunjizRepository
import com.example.data.ThemePreferences
import com.example.firebase.configureAppCheck
import com.example.ui.auth.AuthScreen
import com.example.ui.home.MunjizHomeScreen
import com.example.ui.theme.MunjizTheme
import com.example.ui.theme.ThemePreference
import com.example.viewmodel.MunjizViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    // Configure App Check with launch intent before rendering UI or creating ViewModels
    configureAppCheck(this, intent)

    enableEdgeToEdge()
    setContent {
      val context = LocalContext.current
      val themePrefs = remember { ThemePreferences(context) }
      val themePreference by
        themePrefs.themePreference.collectAsStateWithLifecycle(
          initialValue = ThemePreference.SYSTEM
        )
      val scope = rememberCoroutineScope()

      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MunjizTheme(themePreference = themePreference) {
          AppContent(
            themePreference = themePreference,
            onChangeTheme = { pref -> scope.launch { themePrefs.setThemePreference(pref) } },
          )
        }
      }
    }
  }
}

@Composable
fun AppContent(
  themePreference: ThemePreference,
  onChangeTheme: (ThemePreference) -> Unit,
) {
  var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

  DisposableEffect(Unit) {
    val listener = FirebaseAuth.AuthStateListener { auth -> currentUser = auth.currentUser }
    Firebase.auth.addAuthStateListener(listener)
    onDispose { Firebase.auth.removeAuthStateListener(listener) }
  }

  val user = currentUser
  if (user == null) {
    AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
  } else {
    val uid = user.uid
    key(uid) {
      val munjizViewModel: MunjizViewModel =
        viewModel(
          key = uid,
          factory =
            viewModelFactory {
              initializer {
                val app =
                  checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                  }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MunjizViewModel(
                  repository = MunjizRepository(db),
                  aiService = MunjizAiService(),
                  ttsPlayer = GeminiTtsPlayer(app),
                  currentUserId = uid,
                )
              }
            },
        )

      MunjizHomeScreen(
        viewModel = munjizViewModel,
        userDisplayName = user.displayName,
        themePreference = themePreference,
        onChangeTheme = onChangeTheme,
      )
    }
  }
}
