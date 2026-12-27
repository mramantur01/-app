package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.firebase.RegPhoto
import com.example.i18n.t
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The outline drawn over the camera, so the driver knows what has to be inside. */
enum class PhotoFrame { FACE, FACE_AND_DOC, CARD, SHEET, CAR_END, CAR_SIDE, SEATS_FRONT, SEATS_BACK, TRUNK }

fun frameFor(kind: RegPhoto): PhotoFrame = when (kind) {
    RegPhoto.DRIVER_FACE -> PhotoFrame.FACE
    RegPhoto.SELFIE_DOC -> PhotoFrame.FACE_AND_DOC
    RegPhoto.INSURANCE, RegPhoto.TAXI_LICENSE, RegPhoto.NO_CRIMINAL -> PhotoFrame.SHEET
    RegPhoto.CAR_FRONT, RegPhoto.CAR_BACK -> PhotoFrame.CAR_END
    RegPhoto.CAR_LEFT, RegPhoto.CAR_RIGHT -> PhotoFrame.CAR_SIDE
    RegPhoto.CAR_INTERIOR -> PhotoFrame.SEATS_FRONT
    RegPhoto.CAR_BACK_SEATS -> PhotoFrame.SEATS_BACK
    RegPhoto.CAR_TRUNK -> PhotoFrame.TRUNK
    else -> PhotoFrame.CARD
}

private fun frameHint(kind: RegPhoto): String = when (frameFor(kind)) {
    PhotoFrame.FACE -> t("Поместите лицо в овал", "Бетиңизди сүйрү алкакка жайгаштырыңыз")
    PhotoFrame.FACE_AND_DOC -> t("Лицо в овале, паспорт в рамке под ним", "Бет сүйрү алкакта, паспорт анын астындагы алкакта")
    PhotoFrame.CARD, PhotoFrame.SHEET -> t("Поместите документ целиком в рамку", "Документти толугу менен алкакка жайгаштырыңыз")
    PhotoFrame.CAR_END, PhotoFrame.CAR_SIDE -> t("Машина целиком внутри контура", "Унаа толугу менен алкактын ичинде болсун")
    PhotoFrame.SEATS_FRONT -> t("Откройте переднюю дверь и снимите сиденья чуть спереди, под углом 30°", "Алдыңкы эшикти ачып, отургучтарды алдыраак жактан, 30° бурчта тартыңыз")
    PhotoFrame.SEATS_BACK -> t("Откройте заднюю дверь и снимите сиденье чуть спереди, под углом 30°", "Арткы эшикти ачып, отургучту алдыраак жактан, 30° бурчта тартыңыз")
    PhotoFrame.TRUNK -> t("Откройте багажник и поместите его в контур", "Жүк салгычты ачып, алкакка жайгаштырыңыз")
}

/**
 * Opens our own camera with the outline for [RegPhoto]; the picture comes back upright.
 * Call the returned function to take a photo of that kind.
 */
@Composable
fun rememberFrameCamera(onShot: (Uri) -> Unit): (RegPhoto) -> Unit {
    val context = LocalContext.current
    // Saved: the screen may restart while the permission question is shown.
    var wanted by rememberSaveable { mutableStateOf<String?>(null) }
    var allowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        allowed = ok
        if (!ok) {
            wanted = null
            android.widget.Toast.makeText(context, t("Разрешите камеру, чтобы сделать фото.", "Сүрөт тартуу үчүн камерага уруксат бериңиз."), android.widget.Toast.LENGTH_LONG).show()
        }
    }
    val kind = wanted?.let { name -> RegPhoto.entries.firstOrNull { it.name == name } }
    if (kind != null && allowed) FrameCameraDialog(kind, onClose = { wanted = null }, onShot = { wanted = null; onShot(it) })
    return { k ->
        wanted = k.name
        if (!allowed) ask.launch(Manifest.permission.CAMERA)
    }
}

@Composable
private fun FrameCameraDialog(kind: RegPhoto, onClose: () -> Unit, onShot: (Uri) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val frame = frameFor(kind)
    var front by rememberSaveable { mutableStateOf(frame == PhotoFrame.FACE || frame == PhotoFrame.FACE_AND_DOC) }
    var flash by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val controller = remember { LifecycleCameraController(context) }
    DisposableEffect(owner) {
        controller.bindToLifecycle(owner)
        onDispose { controller.unbind() }
    }
    LaunchedEffect(front) {
        val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        runCatching { controller.cameraSelector = selector }
    }
    LaunchedEffect(flash) { controller.imageCaptureFlashMode = if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF }

    val hidden = dialogHiddenBottom()
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).testTag("frame_camera")) {
            AndroidView(
                factory = { PreviewView(it).apply { this.controller = controller; scaleType = PreviewView.ScaleType.FILL_CENTER } },
                modifier = Modifier.fillMaxSize()
            )
            FrameOverlay(frame, mirrored = kind == RegPhoto.CAR_RIGHT)
            Column(
                Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    // Darker behind the words, so they are read over a white sheet too.
                    .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.65f), 0.75f to Color.Black.copy(alpha = 0.55f), 1f to Color.Transparent))
                    .statusBarsPadding().padding(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.fillMaxWidth()) {
                    IconButton(onClick = onClose, modifier = Modifier.align(Alignment.CenterStart)) {
                        Icon(Icons.Default.Close, contentDescription = t("Закрыть", "Жабуу"), tint = Color.White)
                    }
                    Text(
                        if (frame == PhotoFrame.FACE) t("Сфотографируйте себя", "Өзүңүздү сүрөткө тартыңыз") else kind.title,
                        color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center).padding(horizontal = 52.dp)
                    )
                }
                Text(frameHint(kind), color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
            }
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = hidden).fillMaxWidth().padding(24.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                RoundButton(onClick = { flash = !flash }) {
                    Icon(if (flash) Icons.Default.FlashOn else Icons.Default.FlashOff, contentDescription = t("Вспышка", "Жарк эттиргич"), tint = Color.White)
                }
                Box(
                    Modifier.size(76.dp).border(4.dp, Color.White, CircleShape).padding(7.dp).clip(CircleShape)
                        .background(if (busy) Color.Gray else Color.White)
                        .clickable(enabled = !busy) {
                            busy = true
                            val dir = File(context.cacheDir, "reg_photos").apply { mkdirs() }
                            val file = File(dir, "${kind.id}_${System.currentTimeMillis()}.jpg")
                            val failed = {
                                busy = false
                                android.widget.Toast.makeText(context, t("Не получилось снять. Попробуйте ещё раз.", "Тартылган жок. Кайра аракет кылыңыз."), android.widget.Toast.LENGTH_SHORT).show()
                            }
                            runCatching {
                                controller.takePicture(
                                    ImageCapture.OutputFileOptions.Builder(file).build(),
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                                            scope.launch {
                                                withContext(Dispatchers.IO) { runCatching { turnUpright(file) } }
                                                onShot(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file))
                                            }
                                        }
                                        override fun onError(exception: ImageCaptureException) = failed()
                                    }
                                )
                            }.onFailure { failed() }
                        }
                        .testTag("frame_camera_shutter")
                )
                RoundButton(onClick = { front = !front }) {
                    Icon(Icons.Default.Cameraswitch, contentDescription = t("Сменить камеру", "Камераны алмаштыруу"), tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun RoundButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.size(52.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) { content() }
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

/** Dashed outline for the thing being photographed: white with a dark edge, so it is seen on white paper too. */
@Composable
fun FrameOverlay(frame: PhotoFrame, mirrored: Boolean = false) {
    Canvas(Modifier.fillMaxSize()) {
        drawFrame(frame, mirrored, edge = true)
        drawFrame(frame, mirrored, edge = false)
    }
}

/** [edge]: the dark, slightly wider line under the white one. */
private fun DrawScope.drawFrame(frame: PhotoFrame, mirrored: Boolean, edge: Boolean) {
    val w = size.width
    val h = size.height
    val more = if (edge) 2.5.dp.toPx() else 0f
    val line = Stroke(width = 3.dp.toPx() + more, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14.dp.toPx(), 9.dp.toPx())))
    val white = if (edge) Color.Black.copy(alpha = 0.5f) else Color.White
    // The drawing area: a box of the given width/height ratio in the middle of the screen.
    fun box(ratio: Float, centerY: Float = 0.47f, widthShare: Float = 0.86f): Rect {
        var bw = w * widthShare
        var bh = bw / ratio
        if (bh > h * 0.6f) { bh = h * 0.6f; bw = bh * ratio }
        return Rect(Offset((w - bw) / 2f, h * centerY - bh / 2f), Size(bw, bh))
    }
    fun Rect.x(f: Float) = left + width * (if (mirrored) 1f - f else f)
    fun Rect.y(f: Float) = top + height * f
    fun round(r: Rect, corner: Float) = drawRoundRect(white, r.topLeft, r.size, CornerRadius(corner, corner), style = line)
    // Smooth outlines: "M x y", "L x y", "C x1 y1 x2 y2 x y", "Z", in shares of the box.
    // Inner details are thin and solid, so only the outline to match stands out.
    val thin = Stroke(width = 1.6.dp.toPx() + more)
    val soft = white.copy(alpha = if (edge) 0.3f else 0.7f)
    fun draw(b: Rect, d: String, detail: Boolean = false) {
        val t = d.split(' ')
        val path = Path()
        var n = 0
        fun px() = b.x(t[n++].toFloat())
        fun py() = b.y(t[n++].toFloat())
        while (n < t.size) when (t[n++]) {
            "M" -> { val x = px(); path.moveTo(x, py()) }
            "L" -> { val x = px(); path.lineTo(x, py()) }
            "C" -> { val x1 = px(); val y1 = py(); val x2 = px(); val y2 = py(); val x = px(); path.cubicTo(x1, y1, x2, y2, x, py()) }
            else -> path.close()
        }
        drawPath(path, if (detail) soft else white, style = if (detail) thin else line)
    }
    fun ring(b: Rect, fx: Float, fy: Float, r: Float) = drawCircle(soft, b.width * r, Offset(b.x(fx), b.y(fy)), style = thin)

    when (frame) {
        PhotoFrame.FACE -> box(0.74f, widthShare = 0.66f).let { drawOval(white, it.topLeft, it.size, style = line) }
        PhotoFrame.FACE_AND_DOC -> {
            val face = box(0.74f, centerY = 0.32f, widthShare = 0.46f)
            drawOval(white, face.topLeft, face.size, style = line)
            round(box(1.586f, centerY = 0.69f, widthShare = 0.6f), 16.dp.toPx())
        }
        PhotoFrame.CARD -> round(box(1.586f, widthShare = 0.9f), 16.dp.toPx())
        PhotoFrame.SHEET -> round(box(0.707f, widthShare = 0.84f), 10.dp.toPx())
        PhotoFrame.CAR_END -> box(1.25f, widthShare = 0.92f).let { b ->
            // Front or back of the car.
            draw(b, "M 0.08 0.84 C 0.05 0.82 0.05 0.77 0.05 0.7 L 0.06 0.57 C 0.07 0.49 0.11 0.45 0.17 0.42 L 0.27 0.14 C 0.29 0.09 0.32 0.07 0.38 0.06 C 0.46 0.045 0.54 0.045 0.62 0.06 C 0.68 0.07 0.71 0.09 0.73 0.14 L 0.83 0.42 C 0.89 0.45 0.93 0.49 0.94 0.57 L 0.95 0.7 C 0.95 0.77 0.95 0.82 0.92 0.84 L 0.86 0.85 L 0.86 0.93 C 0.86 0.98 0.74 0.98 0.74 0.93 L 0.74 0.85 L 0.26 0.85 L 0.26 0.93 C 0.26 0.98 0.14 0.98 0.14 0.93 L 0.14 0.85 Z")
            draw(b, "M 0.23 0.4 L 0.31 0.17 C 0.32 0.13 0.35 0.12 0.4 0.11 C 0.47 0.1 0.53 0.1 0.6 0.11 C 0.65 0.12 0.68 0.13 0.69 0.17 L 0.77 0.4 C 0.59 0.37 0.41 0.37 0.23 0.4 Z", detail = true)
            draw(b, "M 0.18 0.4 C 0.15 0.34 0.04 0.34 0.03 0.39 C 0.02 0.45 0.07 0.47 0.14 0.45", detail = true)
            draw(b, "M 0.82 0.4 C 0.85 0.34 0.96 0.34 0.97 0.39 C 0.98 0.45 0.93 0.47 0.86 0.45", detail = true)
            draw(b, "M 0.17 0.48 C 0.35 0.44 0.65 0.44 0.83 0.48", detail = true)
            draw(b, "M 0.09 0.54 C 0.16 0.52 0.25 0.55 0.29 0.6 C 0.23 0.64 0.14 0.64 0.09 0.61 Z", detail = true)
            draw(b, "M 0.91 0.54 C 0.84 0.52 0.75 0.55 0.71 0.6 C 0.77 0.64 0.86 0.64 0.91 0.61 Z", detail = true)
            draw(b, "M 0.35 0.55 L 0.65 0.55 L 0.6 0.65 L 0.4 0.65 Z", detail = true)
            draw(b, "M 0.38 0.7 L 0.62 0.7 L 0.62 0.78 L 0.38 0.78 Z", detail = true)
            draw(b, "M 0.11 0.74 L 0.22 0.74", detail = true)
            draw(b, "M 0.89 0.74 L 0.78 0.74", detail = true)
        }
        PhotoFrame.CAR_SIDE -> box(2.4f, widthShare = 0.96f).let { b ->
            // Sedan seen from the side, the bonnet on the left.
            draw(b, "M 0.11 0.78 L 0.04 0.77 C 0.015 0.75 0.01 0.7 0.012 0.62 L 0.02 0.52 C 0.03 0.45 0.1 0.42 0.27 0.39 C 0.34 0.22 0.4 0.08 0.48 0.06 C 0.55 0.04 0.62 0.05 0.67 0.09 C 0.73 0.15 0.77 0.27 0.82 0.35 C 0.9 0.36 0.96 0.37 0.975 0.4 C 0.99 0.45 0.992 0.55 0.99 0.68 C 0.985 0.75 0.96 0.78 0.89 0.78 C 0.89 0.647 0.845 0.54 0.79 0.54 C 0.735 0.54 0.69 0.647 0.69 0.78 L 0.31 0.78 C 0.31 0.647 0.265 0.54 0.21 0.54 C 0.155 0.54 0.11 0.647 0.11 0.78 Z")
            draw(b, "M 0.31 0.39 C 0.37 0.25 0.42 0.13 0.49 0.12 L 0.52 0.12 L 0.52 0.39 Z", detail = true)
            draw(b, "M 0.55 0.12 C 0.63 0.11 0.67 0.13 0.7 0.18 L 0.78 0.37 L 0.55 0.39 Z", detail = true)
            draw(b, "M 0.53 0.43 L 0.53 0.72", detail = true)
            draw(b, "M 0.31 0.43 C 0.31 0.5 0.315 0.55 0.33 0.6", detail = true)
            draw(b, "M 0.44 0.47 L 0.49 0.47", detail = true)
            draw(b, "M 0.69 0.46 L 0.74 0.46", detail = true)
            draw(b, "M 0.014 0.53 C 0.05 0.52 0.07 0.54 0.08 0.57 L 0.014 0.59", detail = true)
            draw(b, "M 0.988 0.46 L 0.94 0.47 L 0.95 0.55 L 0.99 0.56", detail = true)
            draw(b, "M 0.31 0.37 C 0.285 0.33 0.33 0.31 0.355 0.34 L 0.35 0.39", detail = true)
            for (cx in listOf(0.21f, 0.79f)) { ring(b, cx, 0.78f, 0.083f); ring(b, cx, 0.78f, 0.045f); ring(b, cx, 0.78f, 0.012f) }
        }
        PhotoFrame.SEATS_FRONT -> box(0.85f, widthShare = 0.88f).let { b ->
            // From the open front door, turned about 30 degrees towards the front.
            draw(b, "M 0.38 0.26 C 0.42 0.22 0.74 0.2 0.8 0.26 C 0.86 0.34 0.86 0.5 0.83 0.66 L 0.81 0.72 C 0.7 0.7 0.52 0.7 0.42 0.72 L 0.38 0.68 C 0.34 0.54 0.34 0.34 0.38 0.26 Z")
            draw(b, "M 0.8 0.26 C 0.88 0.27 0.93 0.32 0.92 0.42 C 0.92 0.55 0.9 0.68 0.88 0.76")
            draw(b, "M 0.51 0.06 C 0.55 0.02 0.7 0.02 0.73 0.06 C 0.76 0.1 0.75 0.17 0.72 0.19 C 0.66 0.21 0.57 0.21 0.52 0.19 C 0.49 0.16 0.49 0.09 0.51 0.06 Z")
            draw(b, "M 0.42 0.72 C 0.52 0.7 0.7 0.7 0.81 0.72 C 0.76 0.78 0.7 0.84 0.62 0.86 C 0.48 0.87 0.28 0.86 0.16 0.83 C 0.22 0.77 0.32 0.73 0.42 0.72 Z")
            draw(b, "M 0.16 0.83 C 0.15 0.87 0.16 0.91 0.19 0.92 C 0.32 0.95 0.5 0.96 0.63 0.94 C 0.74 0.9 0.84 0.82 0.88 0.76")
            draw(b, "M 0.45 0.27 C 0.42 0.42 0.43 0.56 0.47 0.69", detail = true)
            draw(b, "M 0.73 0.26 C 0.78 0.4 0.77 0.55 0.73 0.69", detail = true)
            draw(b, "M 0.57 0.205 L 0.57 0.235", detail = true)
            draw(b, "M 0.67 0.205 L 0.67 0.235", detail = true)
            draw(b, "M 0.62 0.86 L 0.63 0.94", detail = true)
            draw(b, "M 0.27 0.945 L 0.25 0.995 L 0.66 0.995 L 0.68 0.935", detail = true)
            draw(b, "M 0.03 0.99 L 0.03 0.45 C 0.05 0.25 0.22 0.02 0.42 0.0 L 0.92 0.0 C 0.96 0.01 0.98 0.04 0.98 0.09 L 0.98 0.99", detail = true)
        }
        PhotoFrame.SEATS_BACK -> box(1.15f, widthShare = 0.94f).let { b ->
            // From the open rear door, turned the same way.
            draw(b, "M 0.14 0.3 C 0.35 0.24 0.7 0.2 0.9 0.22 C 0.96 0.24 0.98 0.3 0.96 0.4 L 0.92 0.6 C 0.7 0.6 0.4 0.66 0.2 0.72 C 0.15 0.58 0.12 0.42 0.14 0.3 Z")
            draw(b, "M 0.22 0.1 C 0.25 0.07 0.35 0.07 0.37 0.1 C 0.39 0.15 0.38 0.22 0.36 0.24 C 0.31 0.26 0.27 0.26 0.23 0.26 C 0.2 0.22 0.2 0.14 0.22 0.1 Z")
            draw(b, "M 0.5 0.09 C 0.53 0.07 0.6 0.07 0.62 0.09 C 0.64 0.13 0.63 0.18 0.61 0.2 C 0.57 0.215 0.54 0.215 0.51 0.215 C 0.48 0.19 0.48 0.12 0.5 0.09 Z")
            draw(b, "M 0.74 0.09 C 0.76 0.075 0.82 0.075 0.83 0.09 C 0.85 0.12 0.84 0.17 0.83 0.19 C 0.8 0.2 0.77 0.2 0.75 0.2 C 0.73 0.17 0.73 0.12 0.74 0.09 Z")
            draw(b, "M 0.2 0.72 C 0.4 0.66 0.7 0.6 0.92 0.6 C 0.95 0.66 0.92 0.7 0.86 0.74 C 0.68 0.78 0.42 0.86 0.18 0.92 C 0.1 0.9 0.04 0.86 0.05 0.82 C 0.09 0.78 0.14 0.74 0.2 0.72 Z")
            draw(b, "M 0.05 0.82 L 0.06 0.9 C 0.09 0.95 0.14 0.98 0.19 0.98 C 0.44 0.92 0.7 0.85 0.87 0.81 L 0.86 0.74")
            draw(b, "M 0.42 0.26 L 0.47 0.65", detail = true)
            draw(b, "M 0.68 0.22 L 0.71 0.61", detail = true)
            draw(b, "M 0.18 0.92 L 0.19 0.98", detail = true)
        }
        PhotoFrame.TRUNK -> box(1.15f, widthShare = 0.92f).let { b ->
            // Lid up, the boot open below it.
            draw(b, "M 0.14 0.32 C 0.17 0.14 0.22 0.04 0.30 0.03 L 0.70 0.03 C 0.78 0.04 0.83 0.14 0.86 0.32 Z")          // lid
            draw(b, "M 0.12 0.42 L 0.88 0.42 C 0.91 0.52 0.93 0.62 0.93 0.74 C 0.80 0.78 0.20 0.78 0.07 0.74 C 0.07 0.62 0.09 0.52 0.12 0.42 Z") // opening
            draw(b, "M 0.07 0.74 L 0.03 0.80 C 0.03 0.93 0.08 0.97 0.16 0.97 L 0.84 0.97 C 0.92 0.97 0.97 0.93 0.97 0.80 L 0.93 0.74") // bumper
            draw(b, "M 0.37 0.83 L 0.63 0.83 L 0.63 0.91 L 0.37 0.91 Z", detail = true)                          // number plate
        }
    }
}
