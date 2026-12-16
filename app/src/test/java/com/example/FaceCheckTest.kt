package com.example

import com.example.util.FaceFacts
import com.example.util.faceProblem
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FaceCheckTest {
    private val good = FaceFacts(faces = 1, faceShare = 0.5f, leftEyeOpen = 0.9f, rightEyeOpen = 0.9f)

    @Test fun aClearFacePasses() = assertNull(faceProblem(good))

    @Test fun badPhotosAreRejected() {
        listOf(
            good.copy(faces = 0), good.copy(faces = 2), good.copy(faceShare = 0.1f), good.copy(turnDeg = 30f),
            good.copy(tiltDeg = -25f), good.copy(leftEyeOpen = 0.1f), good.copy(brightness = 20),
            good.copy(brightness = 240), good.copy(sharpness = 2.0)
        ).forEach { assertNotNull(it.toString(), faceProblem(it)) }
    }
}
