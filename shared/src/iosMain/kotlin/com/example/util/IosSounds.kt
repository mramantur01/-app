@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package com.example.util

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.AudioToolbox.AudioServicesCreateSystemSoundID
import platform.AudioToolbox.AudioServicesPlaySystemSound
import platform.AudioToolbox.SystemSoundID
import platform.AudioToolbox.SystemSoundIDVar
import platform.AudioToolbox.kSystemSoundID_Vibrate
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFURLRef
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.writeToFile
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.dispatch_after
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time
import platform.posix.memcpy

/** Short signals inside the open app. The phone's silent switch mutes them, music goes on. */
internal object IosSounds {
    private val ready = mutableMapOf<SoundCue, SystemSoundID>()

    fun play(cue: SoundCue) {
        val id = ready[cue] ?: load(cue)?.also { ready[cue] = it } ?: return
        AudioServicesPlaySystemSound(id)
    }

    /** The iPhone plays such signals only from a file. */
    private fun load(cue: SoundCue): SystemSoundID? {
        val sound = CueSound.wav(CueSound.notes(cue))
        val path = "${NSTemporaryDirectory()}cue_${cue.name}.wav"
        if (!sound.toData().writeToFile(path, atomically = true)) return null
        @Suppress("UNCHECKED_CAST")
        val url = CFBridgingRetain(NSURL.fileURLWithPath(path)) as CFURLRef
        return memScoped {
            val id = alloc<SystemSoundIDVar>()
            val made = AudioServicesCreateSystemSoundID(url, id.ptr) == 0
            CFRelease(url)
            id.value.takeIf { made }
        }
    }

    /** Three buzzes, like on Android. An iPhone cannot choose their length. */
    fun buzz() = repeat(3) { i ->
        dispatch_after(dispatch_time(DISPATCH_TIME_NOW, i * 900_000_000L), dispatch_get_main_queue()) { AudioServicesPlaySystemSound(kSystemSoundID_Vibrate) }
    }
}

internal fun ByteArray.toData(): NSData = if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

internal fun NSData.toBytes(): ByteArray =
    ByteArray(length.toInt()).also { all -> if (all.isNotEmpty()) all.usePinned { memcpy(it.addressOf(0), bytes, length) } }
