package com.example.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.data.firebase.RegPhoto
import com.example.data.firebase.RegistrationRepository
import com.example.i18n.t
import com.example.util.FaceResult
import com.example.util.checkFacePhoto
import java.io.File
import kotlinx.coroutines.launch

private fun decodeFace(data: String): ImageBitmap? = runCatching {
    val bytes = Base64.decode(data, Base64.DEFAULT)
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}.getOrNull()

/**
 * The driver's face in the profile header. A tap takes a new one with the camera; the phone checks
 * it (one face, close, straight, eyes open, not dark or blurred) and saves it only if it passes.
 */
@Composable
fun DriverFaceAvatar(initial: String) {
    val context = LocalContext.current
    val preview = androidx.compose.ui.platform.LocalInspectionMode.current
    val repo = remember { if (preview) null else runCatching { RegistrationRepository(context.applicationContext) }.getOrNull() }
    val scope = rememberCoroutineScope()
    var face by remember { mutableStateOf<ImageBitmap?>(null) }
    var open by rememberSaveable { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var shot by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(repo) { repo?.fetchOwnFace()?.let { face = decodeFace(it) } }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = shot?.let(android.net.Uri::parse)
        if (!ok || uri == null || repo == null) return@rememberLauncherForActivityResult
        checking = true
        message = null
        scope.launch {
            message = when (val result = checkFacePhoto(context.applicationContext, uri)) {
                is FaceResult.Bad -> result.reason
                is FaceResult.Ok -> {
                    if (repo.saveDocPhoto(RegPhoto.DRIVER_FACE, result.data).isFailure) {
                        t("Фото не сохранилось. Проверьте интернет.", "Сүрөт сакталган жок. Интернетти текшериңиз.")
                    } else {
                        face = decodeFace(result.data)
                        if (repo.saveOwnAvatar(result.data)) t("Проверка пройдена. Пассажиры увидят это фото.", "Текшерүүдөн өттү. Жүргүнчүлөр ушул сүрөттү көрөт.")
                        else t("Проверка пройдена, фото сохранено. Пассажиры увидят его после подтверждения таксопарка.", "Текшерүүдөн өттү, сүрөт сакталды. Таксопарк ырастагандан кийин жүргүнчүлөр көрөт.")
                    }
                }
            }
            checking = false
        }
    }

    Box(Modifier.size(64.dp).testTag("driver_face_avatar").clickable { message = null; open = true }) {
        Box(Modifier.size(60.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            val img = face
            if (img != null) Image(img, contentDescription = t("Ваше фото", "Сүрөтүңүз"), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Text(initial, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        Box(Modifier.align(Alignment.BottomEnd).size(24.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.PhotoCamera, contentDescription = t("Сменить фото", "Сүрөттү алмаштыруу"), tint = Color(0xFF1F5E46), modifier = Modifier.size(15.dp))
        }
    }

    if (open) AlertDialog(
        onDismissRequest = { if (!checking) open = false },
        title = { Text(t("Фото водителя", "Айдоочунун сүрөтү")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                face?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(140.dp).clip(CircleShape)) }
                Text(t("Только ваше лицо: смотрите прямо, без тёмных очков, маски и головного убора, на светлом месте. Переключите камеру на переднюю.", "Жүзүңүз гана: түз караңыз, кара көз айнексиз, маскасыз жана баш кийимсиз, жарык жерде. Алдыңкы камераны тандаңыз."), style = MaterialTheme.typography.bodyMedium)
                if (checking) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(t("Проверяем фото…", "Сүрөт текшерилүүдө…"))
                }
                message?.let { Text(it, fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("driver_face_message")) }
            }
        },
        confirmButton = {
            Button(enabled = !checking, onClick = {
                val dir = File(context.cacheDir, "reg_photos").apply { mkdirs() }
                val file = File(dir, "face_${System.currentTimeMillis()}.jpg")
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                shot = uri.toString()
                runCatching { camera.launch(uri) }
            }) { Text(t("Снять", "Тартуу")) }
        },
        dismissButton = { TextButton(enabled = !checking, onClick = { open = false }) { Text(t("Закрыть", "Жабуу")) } }
    )
}
