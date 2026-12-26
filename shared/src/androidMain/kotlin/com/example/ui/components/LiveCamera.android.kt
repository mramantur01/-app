package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.firebase.PhotoRef
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

actual class LiveCamera(private val context: Context, private val scope: CoroutineScope) {
    internal val controller = LifecycleCameraController(context)

    actual fun shoot(name: String, onDone: (PhotoRef?) -> Unit) {
        val dir = File(context.cacheDir, "reg_photos").apply { mkdirs() }
        val file = File(dir, "${name}_${System.currentTimeMillis()}.jpg")
        runCatching {
            controller.takePicture(
                ImageCapture.OutputFileOptions.Builder(file).build(),
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                        scope.launch {
                            withContext(Dispatchers.IO) { runCatching { turnUpright(file) } }
                            onDone(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file))
                        }
                    }
                    override fun onError(exception: ImageCaptureException) = onDone(null)
                }
            )
        }.onFailure { onDone(null) }
    }
}

@Composable
actual fun rememberLiveCamera(front: Boolean, flash: Boolean): LiveCamera {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val camera = remember { LiveCamera(context, scope) }
    DisposableEffect(owner) {
        camera.controller.bindToLifecycle(owner)
        onDispose { camera.controller.unbind() }
    }
    LaunchedEffect(front) {
        val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        runCatching { camera.controller.cameraSelector = selector }
    }
    LaunchedEffect(flash) { camera.controller.imageCaptureFlashMode = if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF }
    return camera
}

@Composable
actual fun LiveCameraView(camera: LiveCamera, modifier: Modifier) = AndroidView(
    factory = { PreviewView(it).apply { controller = camera.controller; scaleType = PreviewView.ScaleType.FILL_CENTER } },
    modifier = modifier
)

@Composable
actual fun rememberCameraPermission(onRefused: () -> Unit): CameraPermission {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        allowed = ok
        if (!ok) onRefused()
    }
    return CameraPermission(allowed) { ask.launch(Manifest.permission.CAMERA) }
}

/** Saves the picture turned the way it was taken, so every later reader sees it upright. */
private fun turnUpright(file: File) {
    val degrees = when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> return
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2560) sample *= 2
    val bmp = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return
    val turned = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(degrees) }, true)
    file.outputStream().use { turned.compress(Bitmap.CompressFormat.JPEG, 90, it) }
}
