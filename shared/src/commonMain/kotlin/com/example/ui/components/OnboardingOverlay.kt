package com.example.ui.components

import com.example.i18n.t
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kgtaxi.shared.res.Res
import com.kgtaxi.shared.res.img_kg_food_hero_1795421299190
import com.kgtaxi.shared.res.img_kyrgyzstan_tour_1795421299618
import com.kgtaxi.shared.res.img_uber_black_sedan_1795421299011
import com.example.ui.theme.UberBlue
import com.example.ui.theme.UberGreen

private data class OnboardingSlide(
    val title: String,
    val subtitle: String,
    val badge: String,
    val icon: ImageVector,
    val imageRes: DrawableResource
)

@Composable
fun OnboardingOverlay(
    onComplete: () -> Unit
) {
    val slides = remember {
        listOf(
            OnboardingSlide(
                title = t("KG Taxi — весь Кыргызстан в одном приложении", "KG Taxi — бүт Кыргызстан бир тиркемеде"),
                subtitle = t("Такси по городу и поездки между городами Кыргызстана. Водители проверены, цена известна до поездки.", "Шаар ичинде такси жана Кыргызстандын шаарларынын ортосунда сапарлар. Айдоочулар текшерилген, баа сапарга чейин белгилүү."),
                badge = t("ВЕСЬ КЫРГЫЗСТАН", "БҮТ КЫРГЫЗСТАН"),
                icon = Icons.Default.DirectionsCar,
                imageRes = Res.drawable.img_uber_black_sedan_1795421299011
            ),
            OnboardingSlide(
                title = t("Честная цена и живой статус", "Так баа жана тирүү абал"),
                subtitle = t("Видите цену заранее, имя водителя, машину и номер. Уведомим, когда водитель примет заказ и когда подъедет.", "Бааны, айдоочунун атын, унааны жана номерин алдын ала көрөсүз. Айдоочу буйрутманы алганда жана келгенде кабарлайбыз."),
                badge = t("ПРОЗРАЧНО", "АЧЫК"),
                icon = Icons.Default.AutoAwesome,
                imageRes = Res.drawable.img_kyrgyzstan_tour_1795421299618
            ),
            OnboardingSlide(
                title = t("Безопасность: PIN, SOS 112 и оплата наличными", "Коопсуздук: PIN, SOS 112 жана накталай төлөм"),
                subtitle = t("4-значный PIN посадки, кнопка SOS (звонок 112 и SMS близким), «Поделиться поездкой» и оплата наличными водителю.", "Отургузуудагы 4 сандуу PIN, SOS баскычы (112ге чалуу жана жакындарга SMS), «Сапарды бөлүшүү» жана айдоочуга накталай төлөө."),
                badge = t("БЕЗОПАСНОСТЬ", "КООПСУЗДУК"),
                icon = Icons.Default.Shield,
                imageRes = Res.drawable.img_kg_food_hero_1795421299190
            )
        )
    }

    var page by remember { mutableIntStateOf(0) }
    val slide = slides[page]

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.Black
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "KG TAXI",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 20.sp
                )
                TextButton(
                    onClick = onComplete,
                    modifier = Modifier.testTag("onboarding_skip_button")
                ) {
                    Text(t("Пропустить", "Өткөрүп жиберүү"), color = Color.White.copy(alpha = 0.75f))
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(24.dp))
                ) {
                    Image(
                        painter = painterResource(slide.imageRes),
                        contentDescription = slide.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(slide.icon, contentDescription = null, tint = UberGreen, modifier = Modifier.size(16.dp))
                            Text(slide.badge, color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Text(
                    text = slide.title,
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = slide.subtitle,
                    color = Color.White.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    slides.indices.forEach { idx ->
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(if (idx == page) 26.dp else 8.dp)
                                .clip(CircleShape)
                                .background(if (idx == page) UberBlue else Color.White.copy(alpha = 0.3f))
                        )
                    }
                }

                Button(
                    onClick = {
                        if (page < slides.lastIndex) page++ else onComplete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("onboarding_next_button")
                ) {
                    Text(
                        text = if (page < slides.lastIndex) t("Далее", "Кийинки") else t("Начать поездки", "Сапарларды баштоо"),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp
                    )
                }
            }
        }
    }
}
