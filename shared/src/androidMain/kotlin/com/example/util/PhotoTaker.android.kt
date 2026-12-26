package com.example.util

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.data.db.PhoneContext
import com.example.data.firebase.PhotoRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
actual fun rememberPhotoTaker(name: String, onTaken: (PhotoRef) -> Unit): PhotoTaker {
    val context = LocalContext.current
    // The phone's own photo picker: needs no permission.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(onTaken) }
    var shot by rememberSaveable { mutableStateOf<String?>(null) }
    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) shot?.let { onTaken(Uri.parse(it)) }
    }
    val openCamera = {
        val dir = File(context.cacheDir, "delivery").apply { mkdirs() }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(dir, "${name}_${System.currentTimeMillis()}.jpg"))
        shot = uri.toString()
        take.launch(uri)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) openCamera() }
    return PhotoTaker(
        camera = {
            val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            if (allowed) openCamera() else ask.launch(Manifest.permission.CAMERA)
        },
        gallery = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    )
}

actual fun PhoneContext.photoAt(address: String): PhotoRef? =
    Uri.parse(address).takeIf { uri -> runCatching { contentResolver.openInputStream(uri)?.close() }.isSuccess }

actual suspend fun PhoneContext.readPhoto(address: String): ByteArray? = withContext(Dispatchers.IO) {
    runCatching { contentResolver.openInputStream(Uri.parse(address))?.use { it.readBytes() } }.getOrNull()
}

actual fun PhoneContext.saveToGallery(picture: String, name: String): Boolean = runCatching {
    val bytes = Base64.decode(picture, Base64.DEFAULT)
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching false
    if (Build.VERSION.SDK_INT >= 29) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/KGTaxi")
        }
        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
        contentResolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) } ?: return@runCatching false
        true
    } else {
        @Suppress("DEPRECATION")
        MediaStore.Images.Media.insertImage(contentResolver, bitmap, name, null) != null
    }
}.getOrDefault(false)
