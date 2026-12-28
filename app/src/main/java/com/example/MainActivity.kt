package com.example

import com.google.firebase.auth.FirebaseUser
import com.example.ui.SignedInUser
import com.example.ui.PhoneFrame
import com.example.ui.KgTaxiUiState
import com.example.ui.KgTaxiApp
import com.example.i18n.KgStrings
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import android.Manifest
import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.ui.components.swipeSideways
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.firebase.*
import com.example.data.local.LocalTripEntity
import com.example.ui.KgTaxiViewModel
import com.example.ui.KgTaxiViewModelFactory
import com.example.ui.screens.*
import com.example.util.buildVoiceRecognizerIntent
import com.example.util.PdfReportExporter
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.example.util.AnrReport.sendLastIfAny(applicationContext)

        // STEP 1 (MANDATORY): Configure Firebase App Check with launch intent BEFORE UI or ViewModels
        configureAppCheck(this, intent)
        showOverLockIfNewOrder(intent)
        openTappedOrder(intent)
        // Crash reports say which of the two apps crashed.
        runCatching {
            com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance()
                .setCustomKey("app", if (com.example.util.AppKind.isDriver) "driver" else "passenger")
        }

        enableEdgeToEdge()
        setContent {
            // A touch on an empty place puts the keyboard away, on every page. Buttons and fields take their own touches.
            val focus = androidx.compose.ui.platform.LocalFocusManager.current
            val back = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            androidx.compose.foundation.layout.Box(
                androidx.compose.ui.Modifier.pointerInput(Unit) { detectTapGestures { focus.clearFocus() } }
                    // Only where there is somewhere to go back to: a swipe never closes the app.
                    .swipeSideways(onRight = { if (back?.hasEnabledCallbacks() == true) back.onBackPressed() }),
                propagateMinConstraints = true
            ) { KgTaxiAppRoot() }
        }
    }

    /** A tap on an intercity pre-order notification opens that order. */
    private fun openTappedOrder(intent: android.content.Intent?) {
        if (intent?.getBooleanExtra(com.example.util.SoundAndNotificationManager.EXTRA_MY_TRIPS, false) == true) {
            intent.removeExtra(com.example.util.SoundAndNotificationManager.EXTRA_MY_TRIPS)
            com.example.util.DriverNav.myTrips = true
        }
        val id = intent?.getStringExtra(com.example.util.SoundAndNotificationManager.EXTRA_INTERCITY_ORDER) ?: return
        intent.removeExtra(com.example.util.SoundAndNotificationManager.EXTRA_INTERCITY_ORDER)
        com.example.util.DriverNav.intercityOrderId = id
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        showOverLockIfNewOrder(intent)
        openTappedOrder(intent)
    }

    /** A new order for the driver: show the app over the lock screen, only for this alert. */
    private fun showOverLockIfNewOrder(intent: android.content.Intent?) {
        if (intent?.getBooleanExtra(com.example.util.SoundAndNotificationManager.EXTRA_NEW_ORDER, false) != true) return
        if (android.os.Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
    }

    override fun onStop() {
        super.onStop()
        // Back to normal: the app is not shown over the lock screen at other times.
        if (android.os.Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(false)
            setTurnScreenOn(false)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Closed for good: start fresh next time, unless a driver's shift or a passenger's order is running.
        if (isFinishing && !com.example.util.DriverOnlineService.shiftActive && !com.example.util.RideWaitService.active) {
            com.example.util.AppViewModelOwner.viewModelStore.clear()
        }
    }
}

/** The app's frame with this phone's own windows: sign-in, permissions, speech, saving files. */
@Composable
fun KgTaxiAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: KgTaxiViewModel = viewModel(
        viewModelStoreOwner = com.example.util.AppViewModelOwner,
        factory = remember(context) { KgTaxiViewModelFactory(context) }
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val authUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
    var pendingPdfSingleTrip by remember { mutableStateOf<LocalTripEntity?>(null) }

    // Silent auto-sign-in attempt on startup (single GetGoogleIdOption per request)
    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { /* AuthStateListener handles sync */ },
            onUnauthenticated = { /* Guest local-first mode remains seamlessly usable */ },
            scope = scope
        )
    }

    // Runtime Location & Notifications Permission Launcher
    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val locGranted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (locGranted) {
            viewModel.locateMyGps()
        } else {
            viewModel.locateMyGps() // Uses curated Kyrgyzstan city fallback gracefully
        }
    }

    // Voice Search & Driving Voice Control Launcher
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                viewModel.handleVoiceCommand(spoken)
            }
        }
    }

    // Zero-Permission SAF PDF Export Launcher
    val pdfCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            val res = PdfReportExporter.writeTripsReportPdf(
                context = context,
                uri = uri,
                profile = state.profile,
                trips = state.trips,
                singleTrip = pendingPdfSingleTrip
            )
            pendingPdfSingleTrip = null
            if (res.isSuccess) {
                viewModel.updateProfile { it } // Keeps UI fresh
            }
        }
    }

    val phone = object : PhoneFrame {
        override fun signIn(stay: Boolean, onEnd: (problem: String?) -> Unit) = onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            stay = stay,
            onAuthSuccess = { onEnd(null) },
            onAuthError = onEnd,
            scope = scope,
            onAuthCancelled = { onEnd(null) }
        )

        override fun signOut() = signOutGoogle(
            credentialManager = credentialManager,
            scope = scope,
            onBeforeSignOut = { viewModel.stopCloudObservers() },
            onSignOutComplete = { viewModel.onUserSignedOut() }
        )

        override fun askPlace() {
            val perms = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) perms += Manifest.permission.POST_NOTIFICATIONS
            permissionsLauncher.launch(perms.toTypedArray())
        }

        override fun listen(language: String, prompt: String) {
            try {
                voiceLauncher.launch(buildVoiceRecognizerIntent(langCode = language, prompt = prompt))
            } catch (_: Exception) {
                viewModel.handleVoiceCommand("Аэропорт Манас")
            }
        }

        override fun savePdf(fileName: String, trip: LocalTripEntity?) {
            pendingPdfSingleTrip = trip
            pdfCreateLauncher.launch(fileName)
        }

        @Composable
        override fun DriverCabin(strings: KgStrings, state: KgTaxiUiState, onVoice: () -> Unit, openProfile: Boolean, onProfileOpened: () -> Unit) =
            DriverCabinScreen(
                strings = strings,
                state = state,
                viewModel = viewModel,
                onRequestVoiceCommand = onVoice,
                openProfile = openProfile,
                onProfileOpened = onProfileOpened,
                onSignOut = ::signOut
            )

        @Composable
        override fun BatteryPrompt() = com.example.ui.components.BatteryUnrestrictedPrompt()
    }

    KgTaxiApp(state, remember(authUser) { authUser?.let(::FirebasePerson) }, viewModel, phone)
}

private class FirebasePerson(private val user: FirebaseUser) : SignedInUser {
    override val uid: String get() = user.uid
    override val isAnonymous: Boolean get() = user.isAnonymous
    override val displayName: String? get() = user.displayName
    override val email: String? get() = user.email
    override val phoneNumber: String? get() = user.phoneNumber
}
