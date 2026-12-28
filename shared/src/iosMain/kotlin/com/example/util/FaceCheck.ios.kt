@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.util

import com.example.data.db.PhoneContext
import com.example.data.firebase.PhotoFile
import com.example.data.firebase.PhotoRef
import com.example.data.firebase.smaller
import com.example.i18n.t
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.get
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGColorSpaceCreateDeviceGray
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextDrawImage
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageCreateWithImageInRect
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRef
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.base64EncodedStringWithOptions
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.Vision.VNDetectFaceLandmarksRequest
import platform.Vision.VNFaceLandmarkRegion2D
import platform.Vision.VNFaceObservation
import platform.Vision.VNImageRequestHandler
import kotlin.math.PI

/** A face in the picture, in pixels from the top left corner. */
private class FaceBox(val left: Double, val top: Double, val width: Double, val height: Double)

/** Faces narrower than this part of the picture are people far behind. */
private const val SMALLEST = 0.12
/** The height of an open eye is about this part of its width. */
private const val OPEN_EYE = 0.3f

/** Checks a camera photo on the phone itself (Apple's Vision) and cuts out the portrait. */
actual suspend fun checkFacePhoto(context: PhoneContext, uri: PhotoRef): FaceResult = withContext(Dispatchers.Default) {
    // Drawing it smaller also turns it the way it was taken.
    val photo = (uri as? PhotoFile)?.let { UIImage.imageWithContentsOfFile(it.path) }?.smaller(1600.0) ?: return@withContext photoNotOpened()
    val picture = photo.CGImage ?: return@withContext photoNotOpened()
    try {
        look(picture)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logProblem("FaceCheck", "${e::class.simpleName}")
        cannotCheck()
    }
}

private fun cannotCheck() = FaceResult.Bad(t("Не удалось проверить фото. Снимите ещё раз.", "Сүрөт текшерилген жок. Кайра тартыңыз."))

private fun look(picture: CGImageRef): FaceResult {
    val request = VNDetectFaceLandmarksRequest()
    if (!VNImageRequestHandler(cGImage = picture, options = emptyMap<Any?, Any?>()).performRequests(listOf(request), error = null)) return cannotCheck()
    val found = request.results.orEmpty().filterIsInstance<VNFaceObservation>().sortedByDescending { it.boundingBox.useContents { size.width } }
    val near = found.count { face -> face.boundingBox.useContents { size.width } >= SMALLEST }
    val face = found.firstOrNull()
    if (face == null || near > 1) return FaceResult.Bad(checkNotNull(faceProblem(FaceFacts(near))))
    val width = CGImageGetWidth(picture).toDouble()
    val height = CGImageGetHeight(picture).toDouble()
    // Vision counts from the bottom left corner, in parts of the picture.
    val box = face.boundingBox.useContents {
        val left = (origin.x * width).coerceIn(0.0, width)
        val top = ((1 - origin.y - size.height) * height).coerceIn(0.0, height)
        FaceBox(left, top, minOf(size.width * width, width - left), minOf(size.height * height, height - top))
    }
    if (box.width < 1 || box.height < 1) return FaceResult.Bad(checkNotNull(faceProblem(FaceFacts(0))))
    val (brightness, sharpness) = lightOf(picture, box)
    val problem = faceProblem(
        FaceFacts(
            faces = 1, faceShare = (box.width / width).toFloat(),
            turnDeg = degrees(face.yaw?.doubleValue), tiltDeg = degrees(face.roll?.doubleValue),
            leftEyeOpen = openness(face.landmarks?.leftEye, width, height), rightEyeOpen = openness(face.landmarks?.rightEye, width, height),
            brightness = brightness, sharpness = sharpness
        )
    )
    return if (problem != null) FaceResult.Bad(problem) else portrait(picture, box)?.let { FaceResult.Ok(it) } ?: cannotCheck()
}

private fun degrees(radians: Double?): Float = ((radians ?: 0.0) * 180 / PI).toFloat()

/** 0 = closed, 1 = wide open, by the outline of the eye. */
private fun openness(eye: VNFaceLandmarkRegion2D?, width: Double, height: Double): Float? {
    val points = eye?.pointsInImageOfSize(CGSizeMake(width, height)) ?: return null
    val outline = (0 until eye.pointCount.toInt()).map { points[it].x to points[it].y }
    if (outline.size < 4) return null
    val wide = outline.maxOf { it.first } - outline.minOf { it.first }
    val high = outline.maxOf { it.second } - outline.minOf { it.second }
    return if (wide <= 0) null else (high / wide).toFloat().div(OPEN_EYE).coerceAtMost(1f)
}

private fun lightOf(picture: CGImageRef, box: FaceBox): Pair<Int, Double> {
    val side = 128
    val dots = ByteArray(side * side)
    val cut = CGImageCreateWithImageInRect(picture, CGRectMake(box.left, box.top, box.width, box.height))
    val gray = CGColorSpaceCreateDeviceGray()
    dots.usePinned {
        val paper = CGBitmapContextCreate(it.addressOf(0), side.toULong(), side.toULong(), 8u, side.toULong(), gray, CGImageAlphaInfo.kCGImageAlphaNone.value)
        CGContextDrawImage(paper, CGRectMake(0.0, 0.0, side.toDouble(), side.toDouble()), cut)
        CGContextRelease(paper)
    }
    CGColorSpaceRelease(gray)
    CGImageRelease(cut)
    return lightAndSharpness(IntArray(dots.size) { dots[it].toInt() and 0xFF }, side)
}

/** A square around the face: head and a bit of the shoulders, nothing else in the frame. */
private fun portrait(picture: CGImageRef, face: FaceBox): String? {
    val width = CGImageGetWidth(picture).toDouble()
    val height = CGImageGetHeight(picture).toDouble()
    // Vision's box ends at the eyebrows: a little more room, and a little higher, than on Android.
    val side = minOf(maxOf(face.width, face.height) * 1.9, width, height)
    val left = (face.left + face.width / 2 - side / 2).coerceIn(0.0, width - side)
    val top = (face.top + face.height * 0.42 - side / 2).coerceIn(0.0, height - side)
    val cut = CGImageCreateWithImageInRect(picture, CGRectMake(left, top, side, side)) ?: return null
    val small = UIImage(cGImage = cut).smaller(640.0)
    CGImageRelease(cut)
    return small?.let { UIImageJPEGRepresentation(it, 0.82) }?.base64EncodedStringWithOptions(0u)
}
