package com.example.util

import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** One tone of a signal; [hz] = 0 is a pause. */
data class Note(val hz: Int, val ms: Int)

/** The app's short signals as a sound file, for a phone without ready tones (iPhone). */
object CueSound {
    private const val RATE = 22_050
    private const val LOUDNESS = 0.6
    /** Tones swell and fade this long, so they do not click. */
    private const val EDGE = RATE / 200

    fun notes(cue: SoundCue): List<Note> = when (cue) {
        SoundCue.DRIVER_ASSIGNED -> listOf(Note(1200, 100), Note(0, 80), Note(1200, 100))
        SoundCue.DRIVER_ARRIVED -> listOf(Note(880, 140), Note(0, 60), Note(1320, 220))
        SoundCue.TRIP_COMPLETED -> listOf(Note(660, 120), Note(880, 120), Note(1100, 200))
        SoundCue.RIDE_CHECK_ALERT -> listOf(Note(1320, 125), Note(0, 60), Note(1320, 125), Note(0, 60), Note(1320, 125))
    }

    /** A WAV file: one channel, 16 bits. */
    fun wav(notes: List<Note>): ByteArray {
        val samples = notes.flatMap { note ->
            val count = RATE * note.ms / 1000
            List(count) { i ->
                if (note.hz == 0) 0
                else (sin(2 * PI * note.hz * i / RATE) * min(1.0, min(i, count - 1 - i) / EDGE.toDouble()) * LOUDNESS * Short.MAX_VALUE).toInt()
            }
        }
        val bytes = samples.size * 2
        val out = ArrayList<Byte>(44 + bytes)
        fun word(text: String) = text.forEach { out += it.code.toByte() }
        fun number(value: Int, size: Int) = repeat(size) { out += (value shr (8 * it)).toByte() }
        word("RIFF"); number(36 + bytes, 4); word("WAVE")
        word("fmt "); number(16, 4); number(1, 2); number(1, 2); number(RATE, 4); number(RATE * 2, 4); number(2, 2); number(16, 2)
        word("data"); number(bytes, 4)
        samples.forEach { number(it, 2) }
        return out.toByteArray()
    }
}
