package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.i18n.t
import com.example.ui.PHOTO_CHECK_DAYS

/** Short topics about using the driver app; a tap opens the text. */
private fun trainingTopics(): List<Pair<String, String>> = listOf(
    t("Как выйти на линию", "Линияга кантип чыгуу керек") to t(
        "Откройте вкладку «Заказы» и нажмите «GO». Выйти не получится, если на лицевом счёте пусто или долг по комиссии больше лимита, если просрочен фотоконтроль, а после 12 часов на линии нужен отдых 6 часов. Что мешает, покажет «Профиль» → «Диагностика».",
        "«Буйрутмалар» бөлүмүн ачып, «GO» басыңыз. Жеке эсеп бош болсо же комиссия боюнча карыз лимиттен ашса, фотоконтролдун мөөнөтү өтсө чыга албайсыз, ал эми 12 саат линияда болгондон кийин 6 саат эс алуу керек. Эмне тоскоол экенин «Профиль» → «Диагностика» көрсөтөт."
    ),
    t("Как принять и выполнить заказ", "Буйрутманы кантип кабыл алып аткаруу керек") to t(
        "Когда придёт заказ, примите его или пропустите. У пассажира нажмите «На месте», после посадки «Поехали», в конце завершите поездку. Дорогу откроет кнопка «Навигатор». Позвонить и написать пассажиру можно в панели заказа.",
        "Буйрутма келгенде кабыл алыңыз же өткөрүп жибериңиз. Жүргүнчүгө жеткенде «Жеттим», ал отургандан кийин «Кеттик» басыңыз, аягында сапарды бүтүрүңүз. Жолду «Навигатор» баскычы ачат. Жүргүнчүгө чалуу жана жазуу буйрутма панелинде."
    ),
    t("Оплата, комиссия и счёт", "Төлөм, комиссия жана эсеп") to t(
        "Наличными пассажир платит ту же сумму, что видит у себя. Комиссия сервиса берётся с поездок, всё видно во вкладке «Деньги». Если там «Лицевой счёт», пополняйте его заранее: с пустым счётом заказов нет. Если там долг, переведите его владельцу сервиса.",
        "Жүргүнчү накталай өзү көргөн сумманы эле төлөйт. Сервистин комиссиясы сапарлардан алынат, баары «Акча» бөлүмүндө көрүнөт. Ал жерде «Жеке эсеп» болсо, алдын ала толтуруп туруңуз: эсеп бош болсо буйрутма жок. Карыз болсо, аны сервис ээсине которуңуз."
    ),
    t("Фотоконтроль", "Фотоконтроль") to t(
        "Раз в $PHOTO_CHECK_DAYS дней: ваше фото, паспорт, права и машина. Снимает камера приложения с рамками. Пока проверка просрочена, выйти на линию нельзя. Пройти: «Авто» → «Пройти всё по шагам».",
        "$PHOTO_CHECK_DAYS күндө бир жолу: өзүңүздүн сүрөтүңүз, паспорт, күбөлүк жана унаа. Тиркеменин алкактуу камерасы тартат. Мөөнөтү өтүп кетсе, линияга чыгууга болбойт. Өтүү: «Унаа» → «Баарын кадам менен өтүү»."
    ),
    t("Рейтинг, уровень и приоритет", "Рейтинг, деңгээл жана артыкчылык") to t(
        "Рейтинг это средняя оценка пассажиров. Уровень растёт от поездок за месяц и оценок в пять звёзд. Приоритет это баллы до 100 за фото, документы и хорошую работу. Чем выше уровень и приоритет, тем раньше вы видите новый заказ.",
        "Рейтинг бул жүргүнчүлөрдүн орточо баасы. Деңгээл бир айдагы сапарлардан жана беш жылдыздуу баалардан өсөт. Артыкчылык бул сүрөт, документ жана жакшы иш үчүн 100гө чейинки балл. Деңгээл жана артыкчылык канчалык жогору болсо, жаңы буйрутманы ошончолук эрте көрөсүз."
    ),
    t("Отмены и правила", "Жокко чыгаруу жана эрежелер") to t(
        "Отменить заказ можно в панели заказа, выбрав причину. После «Поехали» пассажир отменить уже не может, только вы. Отменяйте только по серьёзной причине и держите отмены меньше 10%.",
        "Буйрутманы буйрутма панелинде себебин тандап жокко чыгарса болот. «Кеттиктен» кийин жүргүнчү жокко чыгара албайт, сиз гана. Олуттуу себеп менен гана жокко чыгарыңыз, 10%дан аз болсун."
    ),
    t("Безопасность", "Коопсуздук") to t(
        "Пристёгивайтесь и не берите телефон в руки на ходу. Если есть угроза жизни или здоровью, звоните: 102 милиция, 103 скорая, 112 общий номер спасения.",
        "Коопсуздук курун тагыңыз, жүрүп баратканда телефонду колго албаңыз. Өмүргө же ден соолукка коркунуч болсо чалыңыз: 102 милиция, 103 тез жардам, 112 жалпы куткаруу номери."
    )
)

@Composable
internal fun DriverTrainingPage(onClose: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(-1) }
    DriverFullPage(t("Обучение", "Окутуу"), onClose) {
        trainingTopics().forEachIndexed { index, (title, text) ->
            LineCard(Modifier.clickable { open = if (open == index) -1 else index }.testTag("training_$index")) {
                Column(Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.Bold)
                    if (open == index) Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(8.dp))
                Icon(if (open == index) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
            }
        }
    }
}
