package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.i18n.t

/** First screen of the driver app for someone who is not a driver yet. */
@Composable
fun DriverGateScreen(
    isSignedIn: Boolean,
    status: String?,
    accountNo: String = "",
    onSignIn: () -> Unit,
    onApply: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp).testTag("driver_gate"),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            t("KG Водитель", "KG Водитель"),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            when {
                !isSignedIn -> t("Войдите, чтобы принимать заказы.", "Заказ алуу үчүн кириңиз.")
                status == "pending" -> t(
                    "Ваша заявка на проверке. Мы сообщим, когда её одобрят.",
                    "Арызыңыз текшерилүүдө. Жактырылганда кабарлайбыз."
                )
                else -> t(
                    "Чтобы принимать заказы, пройдите регистрацию водителя или курьера.",
                    "Заказ алуу үчүн айдоочу же курьер катары катталыңыз."
                )
            },
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (isSignedIn && accountNo.isNotEmpty()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.testTag("driver_gate_account")) {
                Text(t("Ваш лицевой счёт", "Сиздин жеке эсебиңиз"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(accountNo.chunked(3).joinToString(" "), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
        }
        Button(
            onClick = if (isSignedIn) onApply else onSignIn,
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("driver_gate_button")
        ) {
            Text(
                when {
                    !isSignedIn -> t("Войти через Google", "Google аркылуу кирүү")
                    status == "pending" -> t("Посмотреть заявку", "Арызды көрүү")
                    else -> t("Стать водителем", "Айдоочу болуу")
                },
                fontWeight = FontWeight.Bold
            )
        }
    }
}
