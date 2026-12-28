package com.example.util

import com.example.data.firebase.PhotoRef
import com.example.data.db.PhoneContext
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import com.example.i18n.t
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Checks a camera photo on the phone itself (Google ML Kit) and cuts out the portrait. */
actual suspend fun checkFacePhoto(context: PhoneContext, uri: PhotoRef): FaceResult = withContext(Dispatchers.Default) {
    val notReady = FaceResult.Bad(t("Проверка ещё загружается. Подключите интернет и попробуйте через минуту.", "Текшерүү жүктөлүп жатат. Интернетти күйгүзүп, бир мүнөттөн кийин кайталаңыз."))
    val photo = runCatching { loadUpright(context, uri) }.getOrNull()
        ?: return@withContext photoNotOpened()
    val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.12f)
            .build()
    )
    try {
        val faces = withTimeoutOrNull(60_000) { detector.process(InputImage.fromBitmap(photo, 0)).await() } ?: return@withContext notReady
        val face = faces.singleOrNull() ?: return@withContext FaceResult.Bad(faceProblem(FaceFacts(faces.size))!!)
        val box = Rect(face.boundingBox).apply { if (!intersect(0, 0, photo.width, photo.height)) setEmpty() }
        if (box.isEmpty) return@withContext FaceResult.Bad(faceProblem(FaceFacts(0))!!)
        val (brightness, sharpness) = lightAndSharpness(Bitmap.createBitmap(photo, box.left, box.top, box.width(), box.height()))
        val problem = faceProblem(
            FaceFacts(
                faces = 1, faceShare = box.width().toFloat() / photo.width,
                turnDeg = face.headEulerAngleY, tiltDeg = face.headEulerAngleZ,
                leftEyeOpen = face.leftEyeOpenProbability, rightEyeOpen = face.rightEyeOpenProbability,
                brightness = brightness, sharpness = sharpness
            )
        )
        if (problem != null) return@withContext FaceResult.Bad(problem)
        FaceResult.Ok(portrait(photo, box))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        notReady
    } finally {
        detector.close()
    }
}

/** The photo at most about 1600 px, turned the way it was taken. */
private fun loadUpright(context: Context, uri: Uri): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1600) sample *= 2
    val bmp = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val degrees = context.contentResolver.openInputStream(uri)?.use {
        when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    } ?: 0f
    return if (degrees == 0f) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(degrees) }, true)
}

private fun lightAndSharpness(face: Bitmap): Pair<Int, Double> {
    val n = 128
    val small = Bitmap.createScaledBitmap(face, n, n, true)
    val px = IntArray(n * n).also { small.getPixels(it, 0, n, 0, 0, n, n) }
    val gray = IntArray(px.size) { i -> val c = px[i]; (((c shr 16) and 255) * 3 + ((c shr 8) and 255) * 6 + (c and 255)) / 10 }
    return lightAndSharpness(gray, n)
}

/** A square around the face: head and a bit of the shoulders, nothing else in the frame. */
private fun portrait(photo: Bitmap, face: Rect): String {
    val side = minOf((maxOf(face.width(), face.height()) * 1.7f).toInt(), photo.width, photo.height)
    val left = (face.centerX() - side / 2).coerceIn(0, photo.width - side)
    val top = (face.centerY() - side / 2).coerceIn(0, photo.height - side)
    val cut = Bitmap.createBitmap(photo, left, top, side, side)
    val out = ByteArrayOutputStream()
    (if (side > 640) Bitmap.createScaledBitmap(cut, 640, 640, true) else cut).compress(Bitmap.CompressFormat.JPEG, 82, out)
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}
