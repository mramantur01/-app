@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.util

import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionCategorySoloAmbient
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.setActive
import platform.AudioToolbox.AudioServicesPlaySystemSound
import platform.AudioToolbox.kSystemSoundID_Vibrate
import platform.Foundation.NSFileManager
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSURL
import platform.Foundation.writeToFile
import platform.darwin.DISPATCH_QUEUE_PRIORITY_DEFAULT
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.dispatch_after
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_global_queue
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time

/** The loud signals of KG Driver: a new order and another driver's call for help. */
internal object IosDriverSignals {
    /** The iPhone finds the sounds of notifications by name in Library/Sounds. The server names these files too (functions/index.js). */
    const val NEW_ORDER_SOUND = "new_order.wav"
    private const val SIREN = "help.wav"
    private const val ORDER_MS = 10_000L
    private const val SIREN_MS = 20_000L

    private var order: String? = null
    private var orderUntil = 0L
    private var orderRun = 0
    private var siren: AVAudioPlayer? = null
    private var sirenRun = 0

    /** Three calls of three rising tones: about five seconds. */
    private val ringing = List(3) { listOf(Note(1050, 160), Note(0, 50), Note(1320, 160), Note(0, 50), Note(1760, 320), Note(0, 60), Note(1760, 320), Note(0, 500)) }.flatten()
    /** Ten turns of the siren. In the app it is played round and round, a push of the server plays it once. */
    private val wail = List(10) { listOf(Note(960, 480), Note(720, 480)) }.flatten()

    private fun soundFile(name: String): String = "${NSHomeDirectory()}/Library/Sounds/$name"

    /** Makes the sound files once. */
    fun prepare() = dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u)) {
        NSFileManager.defaultManager.createDirectoryAtPath("${NSHomeDirectory()}/Library/Sounds", withIntermediateDirectories = true, attributes = null, error = null)
        listOf(NEW_ORDER_SOUND to ringing, SIREN to wail).forEach { (name, notes) ->
            if (!NSFileManager.defaultManager.fileExistsAtPath(soundFile(name))) CueSound.wav(notes).toData().writeToFile(soundFile(name), atomically = true)
        }
    }

    private fun later(ms: Long, what: () -> Unit) =
        dispatch_after(dispatch_time(DISPATCH_TIME_NOW, ms * 1_000_000L), dispatch_get_main_queue()) { what() }

    val shaking: Boolean get() = order != null && nowMillis() < orderUntil

    /** Shakes until the order is taken, skipped or gone, and never longer than ten seconds. */
    fun shake(id: String) {
        if (id == order && shaking) return
        order = id
        orderUntil = nowMillis() + ORDER_MS
        pulse(++orderRun)
    }

    private fun pulse(run: Int) {
        if (run != orderRun || !shaking) return
        AudioServicesPlaySystemSound(kSystemSoundID_Vibrate)
        later(1_000L) { pulse(run) }
    }

    fun stopShaking() { order = null; orderRun++ }

    /** Heard with the silent switch on too. */
    fun startSiren() {
        stopSiren()
        // A phone without free space has no sound file, and a player without a file closes the app.
        if (!NSFileManager.defaultManager.fileExistsAtPath(soundFile(SIREN))) return
        val sound = AVAudioSession.sharedInstance()
        sound.setCategory(AVAudioSessionCategoryPlayback, error = null)
        sound.setActive(true, error = null)
        siren = AVAudioPlayer(contentsOfURL = NSURL.fileURLWithPath(soundFile(SIREN)), error = null).apply {
            numberOfLoops = -1
            play()
        }
        val run = ++sirenRun
        later(SIREN_MS) { if (run == sirenRun) stopSiren() }
    }

    fun stopSiren() {
        val player = siren ?: return
        siren = null
        player.stop()
        val sound = AVAudioSession.sharedInstance()
        sound.setActive(false, withOptions = AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation, error = null)
        sound.setCategory(AVAudioSessionCategorySoloAmbient, error = null)
    }
}
