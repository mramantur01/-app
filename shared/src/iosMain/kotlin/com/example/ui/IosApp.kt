@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.window.ComposeUIViewController
import com.example.data.db.Cloud
import com.example.data.db.IosAccounts
import com.example.data.db.IosCloud
import com.example.data.db.IosPhone
import com.example.data.firebase.AiRouteAssistant
import com.example.data.firebase.FirestoreSyncRepository
import com.example.data.firebase.IosAiModel
import com.example.data.firebase.RideRepository
import com.example.data.local.LocalTripEntity
import com.example.data.local.iosDatabase
import com.example.data.local.iosPreferences
import com.example.i18n.KgStrings
import com.example.ui.screens.DriverCabinScreen
import com.example.util.AppKind
import com.example.util.IosBackground
import com.example.util.IosDriverSignals
import com.example.util.IosNotices
import com.example.util.IosPhoneJobs
import com.example.util.IosPush
import com.example.util.NewsAlerts
import com.example.util.RoadServer
import com.example.util.ThisPhone
import com.example.util.TripsReport
import com.example.util.askForPlace
import com.example.util.savePdf
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.UIKit.UIViewController
import swiftPMImport.dev.gitlive.firebase.auth.FIRAuth

/** All that the iPhone's own part of the app (Swift, folder iosApp) calls. */
object IosApp {
    /** One for the whole life of the app: orders are watched with the window closed too. */
    private val viewModel by lazy {
        KgTaxiViewModel(
            IosPhone, IosPhoneJobs, iosDatabase.dao(), FirestoreSyncRepository(IosPhone),
            AiRouteAssistant(IosAiModel()), iosPreferences, RideRepository(IosPhone)
        )
    }

    private fun setting(name: String): String = NSBundle.mainBundle.objectForInfoDictionaryKey(name) as? String ?: ""

    /** While the app is starting, before any window. */
    fun start() {
        IosCloud.start(version = setting("CFBundleShortVersionString"))
        RoadServer.mapboxToken = setting("MapboxToken")
        Cloud.onSeatRequest = { tripId -> NewsAlerts.watchRequest(IosPhone, tripId) }
        ThisPhone.jobs = IosPhoneJobs
        if (AppKind.isDriver) IosDriverSignals.prepare()
        IosNotices.start()
        IosBackground.register()
        IosPush.start()
    }

    /** Apple gave this phone an address for pushes. */
    fun phoneIs(token: NSData) = IosPush.phoneIs(token)

    /** The browser came back from the sign-in page. False when the link is about something else. */
    fun opened(link: NSURL): Boolean = FIRAuth.auth().canHandleURL(link)

    /** The app's only window. */
    fun window(): UIViewController = ComposeUIViewController {
        val state by viewModel.uiState.collectAsState()
        val person by remember { IosAccounts.person() }.collectAsState(IosAccounts.now)
        val phone = remember { IosFrame(viewModel) }
        val focus = LocalFocusManager.current
        // A touch on an empty place puts the keyboard away, on every page. Buttons and fields take their own touches.
        Box(Modifier.pointerInput(Unit) { detectTapGestures { focus.clearFocus() } }, propagateMinConstraints = true) {
            KgTaxiApp(state, person, viewModel, phone)
        }
    }
}

/** The iPhone's own windows for the shared frame of the app. */
private class IosFrame(private val viewModel: KgTaxiViewModel) : PhoneFrame {
    private val scope = MainScope()

    override fun signIn(stay: Boolean, onEnd: (problem: String?) -> Unit) { scope.launch { onEnd(IosSignIn.google(stay)) } }
    override val signInWithApple = { stay: Boolean, onEnd: (problem: String?) -> Unit -> scope.launch { onEnd(IosSignIn.apple(stay)) }; Unit }

    override fun signOut() {
        viewModel.stopCloudObservers()
        IosAccounts.signOut()
        viewModel.onUserSignedOut()
    }

    /** The iPhone asks one question at a time: first the place, then the notifications. */
    override fun askPlace() {
        scope.launch {
            askForPlace()
            viewModel.locateMyGps()
            IosNotices.ask()
        }
    }

    /** Voice commands are switched off in the app (FeatureFlags.VOICE_COMMANDS). */
    override fun listen(language: String, prompt: String) = Unit

    override fun savePdf(fileName: String, trip: LocalTripEntity?) {
        val state = viewModel.uiState.value
        savePdf(fileName, TripsReport.page(state.profile, state.trips, trip))
    }

    @Composable
    override fun DriverCabin(strings: KgStrings, state: KgTaxiUiState, onVoice: () -> Unit, openProfile: Boolean, onProfileOpened: () -> Unit) =
        DriverCabinScreen(
            strings = strings, state = state, viewModel = viewModel, onRequestVoiceCommand = onVoice,
            openProfile = openProfile, onProfileOpened = onProfileOpened, onSignOut = ::signOut
        )

    /** An iPhone has no such limit to ask about. */
    @Composable
    override fun BatteryPrompt() = Unit
}
