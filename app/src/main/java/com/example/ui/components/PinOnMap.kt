package com.example.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.i18n.t
import com.example.ui.theme.isAppDark

/** From the tip of the pin to the top of its head. */
private val PinHeight = 58.dp
private val HintYellow = Color(0xFFFFD54F)

/** The pin over the middle of the map: it stands on the place, and rises over a cross while the map moves under it. */
@Composable
internal fun BoxScope.StandingPin(color: Color, moving: Boolean) {
    val lift by animateDpAsState(if (moving) 14.dp else 0.dp, label = "pin")
    // On the dark map the shadow and the cross are light, or nobody would see them.
    val dark = isAppDark()
    val mark = if (dark) Color.White else Color(0xFF1F2D30)
    Canvas(Modifier.align(Alignment.Center).size(48.dp, PinHeight * 2 + 40.dp)) {
        val ground = Offset(size.width / 2, size.height / 2)
        // The shadow on the ground marks the exact place.
        drawOval(mark.copy(alpha = 0.32f), Offset(ground.x - 11.dp.toPx(), ground.y - 4.dp.toPx()), Size(22.dp.toPx(), 8.dp.toPx()))
        if (lift > 2.dp) {
            val arm = 4.5.dp.toPx()
            for (side in listOf(-1f, 1f)) drawLine(
                mark, Offset(ground.x - arm, ground.y - arm * side), Offset(ground.x + arm, ground.y + arm * side), 2.dp.toPx(), StrokeCap.Round
            )
        }
        val foot = ground.y - lift.toPx()
        val head = Offset(ground.x, foot - PinHeight.toPx() + 17.dp.toPx())
        drawLine(lerp(color, if (dark) Color.White else Color.Black, 0.35f), head, Offset(ground.x, foot), 4.dp.toPx(), StrokeCap.Round)
        drawCircle(Color.White, 17.dp.toPx(), head)
        drawCircle(color, 14.5.dp.toPx(), head)
        drawCircle(Color.White, 5.5.dp.toPx(), head)
    }
}

/** What happens at the place under the pin, in a cloud over its head. */
@Composable
internal fun BoxScope.PinNote(text: String) {
    val cloud = if (isAppDark()) Color.White else Color(0xFF1F2D30)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.align(Alignment.Center).graphicsLayer { translationY = -size.height / 2 - (PinHeight + 6.dp).toPx() }
    ) {
        // Not a Surface: that one keeps the finger to itself, and the map under the cloud would not move.
        Text(
            text, color = if (isAppDark()) Color(0xFF1F2D30) else Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 250.dp).background(cloud, RoundedCornerShape(14.dp)).padding(horizontal = 16.dp, vertical = 10.dp).testTag("pin_note")
        )
        Canvas(Modifier.size(18.dp, 9.dp)) {
            drawPath(Path().apply { lineTo(size.width, 0f); lineTo(size.width / 2, size.height); close() }, cloud)
        }
    }
}

/** The very first order: the map moves, the pin does not. It is laid over the darkened page, around the pin. */
@Composable
internal fun PinLesson(arrows: Boolean, onUnderstood: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (arrows) Canvas(Modifier.padding(bottom = 12.dp).size(132.dp, 24.dp)) {
            val middle = size.height / 2
            val tip = 9.dp.toPx()
            drawLine(Color.White, Offset(tip, middle), Offset(size.width - tip, middle), 2.dp.toPx())
            for ((end, inward) in listOf(0f to tip * 1.4f, size.width to -tip * 1.4f)) drawPath(
                Path().apply { moveTo(end, middle); lineTo(end + inward, middle - tip * 0.7f); lineTo(end + inward, middle + tip * 0.7f); close() }, Color.White
            )
            drawCircle(HintYellow, 11.dp.toPx(), Offset(size.width / 2, middle))
        }
        Text(
            t("Двигайте карту и поставьте метку туда, где сядете в машину", "Картаны жылдырып, белгини машинага отура турган жериңизге коюңуз"),
            color = Color.White, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium, modifier = Modifier.widthIn(max = 300.dp)
        )
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = onUnderstood,
            colors = ButtonDefaults.buttonColors(containerColor = HintYellow, contentColor = Color(0xFF1F2D30)),
            shape = CircleShape,
            modifier = Modifier.heightIn(min = 48.dp).testTag("pin_lesson_ok")
        ) { Text(t("Понятно", "Түшүндүм"), fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp)) }
    }
}

/** The white ring around the pin during the lesson. */
@Composable
internal fun BoxScope.PinRing() {
    Box(
        Modifier.align(Alignment.Center).offset(y = -PinHeight / 2).size(92.dp).border(2.dp, Color.White, CircleShape)
    )
}
