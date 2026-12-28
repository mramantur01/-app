package com.example.util

import com.example.data.db.PhoneContext
import com.example.data.firebase.PhotoRef
import com.example.i18n.t
import kotlin.math.abs

/** What the automatic check found on a driver's face photo. */
data class FaceFacts(
    val faces: Int,
    /** Width of the face divided by the width of the picture. */
    val faceShare: Float = 0f,
    val turnDeg: Float = 0f,
    val tiltDeg: Float = 0f,
    val leftEyeOpen: Float? = null,
    val rightEyeOpen: Float? = null,
    /** 0 black … 255 white, measured on the face. */
    val brightness: Int = 128,
    /** Higher is sharper. */
    val sharpness: Double = 100.0
)

/** Null when the photo is good, otherwise what the driver has to change. */
fun faceProblem(f: FaceFacts): String? = when {
    f.faces == 0 -> t("Лицо не найдено. Снимите только своё лицо.", "Бет табылган жок. Өз жүзүңүздү гана тартыңыз.")
    f.faces > 1 -> t("На фото несколько людей. Нужны только вы.", "Сүрөттө бир нече адам бар. Өзүңүз гана болушуңуз керек.")
    f.faceShare < 0.25f -> t("Лицо слишком далеко. Поднесите телефон ближе.", "Бет өтө алыс. Телефонду жакыныраак кармаңыз.")
    abs(f.turnDeg) > 18f || abs(f.tiltDeg) > 18f -> t("Смотрите прямо в камеру и не наклоняйте голову.", "Камерага түз караңыз, башыңызды кыйшайтпаңыз.")
    (f.leftEyeOpen ?: 1f) < 0.4f || (f.rightEyeOpen ?: 1f) < 0.4f -> t("Глаза должны быть открыты и видны: снимите тёмные очки.", "Көздөр ачык көрүнүшү керек: кара көз айнекти чечиңиз.")
    f.brightness < 55 -> t("Слишком темно. Встаньте лицом к свету.", "Өтө караңгы. Жарыкка карап туруңуз.")
    f.brightness > 225 -> t("Слишком светло. Отойдите от яркого света.", "Өтө жарык. Күчтүү жарыктан четтеңиз.")
    f.sharpness < 12.0 -> t("Фото размыто. Держите телефон ровно и снимите ещё раз.", "Сүрөт бүдөмүк. Телефонду бекем кармап, кайра тартыңыз.")
    else -> null
}

sealed interface FaceResult {
    /** The portrait cut around the face, as Base64 JPEG. */
    class Ok(val data: String) : FaceResult
    class Bad(val reason: String) : FaceResult
}

/** Checks a camera photo on the phone itself and cuts out the portrait. */
expect suspend fun checkFacePhoto(context: PhoneContext, uri: PhotoRef): FaceResult

internal fun photoNotOpened() = FaceResult.Bad(t("Не удалось открыть фото. Снимите ещё раз.", "Сүрөт ачылган жок. Кайра тартыңыз."))

/**
 * How light the face is (0 black … 255 white) and how sharp: [gray] is the face as [side] × [side] dots.
 */
internal fun lightAndSharpness(gray: IntArray, side: Int): Pair<Int, Double> {
    var sum = 0.0
    var squares = 0.0
    var count = 0
    for (y in 1 until side - 1) for (x in 1 until side - 1) {
        val i = y * side + x
        val edge = (4 * gray[i] - gray[i - 1] - gray[i + 1] - gray[i - side] - gray[i + side]).toDouble()
        sum += edge; squares += edge * edge; count++
    }
    val mean = sum / count
    return gray.average().toInt() to (squares / count - mean * mean)
}
