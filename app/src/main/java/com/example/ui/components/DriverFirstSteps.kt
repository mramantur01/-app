package com.example.ui.components

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.i18n.t

private const val PREFS = "kg_driver_guide"
private const val KEY_SEEN = "seen"

fun driverFirstStepsSeen(context: Context): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SEEN, false)

/** Shown once to a driver: how to go on the line, take orders and pay the commission. */
@Composable
fun DriverFirstSteps(context: Context, onDone: () -> Unit) {
    val steps = listOf(
        t("1. Выйти на линию", "1. Линияга чыгуу") to
            t("Нажмите большую кнопку GO. Чтобы отдохнуть — «Уйти с линии».", "Чоң GO баскычын басыңыз. Эс алуу үчүн — «Линиядан чыгуу»."),
        t("2. Не пропускать заказы", "2. Буйрутмаларды өткөрбөө") to
            t("Разрешите уведомления, геолокацию и работу без ограничений батареи.", "Билдирмелерге, жайгашкан жерге жана батареяны чектөөсүз иштөөгө уруксат бериңиз."),
        t("3. Поездка", "3. Сапар") to
            t("Примите заказ, доедьте до пассажира и спросите у него PIN, чтобы начать.", "Буйрутманы алып, жүргүнчүгө барыңыз жана баштоо үчүн андан PIN сураңыз."),
        t("4. Деньги", "4. Акча") to
            t("Комиссия сервиса видна во вкладке «Деньги». Там же — куда её перевести.", "Кызмат комиссиясы «Акча» бөлүмүндө көрүнөт. Кайда которуу да ошол жерде.")
    )
    fun close() {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_SEEN, true).apply()
        onDone()
    }
    AlertDialog(
        onDismissRequest = ::close,
        modifier = Modifier.testTag("driver_first_steps"),
        title = { Text(t("Как работать водителю", "Айдоочу кантип иштейт")) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                steps.forEach { (title, body) ->
                    Column {
                        Text(title, fontWeight = FontWeight.Bold)
                        Text(body)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = ::close, modifier = Modifier.testTag("driver_first_steps_ok")) { Text(t("Понятно", "Түшүндүм")) } }
    )
}
