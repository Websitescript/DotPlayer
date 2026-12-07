package com.meliora.app

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.media3.common.Player
import kotlinx.coroutines.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

val Lime = Color(0xFFC8F31D)
val Bg = Color(0xFF0E0F0D)
val Fg = Color.White
val Dim = Color(0xFF8E9088)
val Faint = Color(0xFF2B2D28)
val Chip = Color(0xFF22241F)
val Card = Color(0xFF181A16)
val Heart = Color(0xFFE5232B)
val Danger = Color(0xFFE5484D)

fun Modifier.backdrop(): Modifier = this.background(Bg).drawBehind {
    drawRect(
        Brush.radialGradient(
            listOf(Color(0x4D7A9A10), Color.Transparent),
            center = Offset(size.width * 0.95f, size.height * 0.92f), radius = size.width * 1.15f
        )
    )
    drawRect(
        Brush.radialGradient(
            listOf(Color(0x2E4B6A10), Color.Transparent),
            center = Offset(size.width * 0.05f, size.height * 0.02f), radius = size.width * 0.9f
        )
    )
}

@Composable
fun EMark(sz: Dp, disc: Color = Color.White, ink: Color = Color.Black) {
    Canvas(Modifier.size(sz)) {
        val w = this.size.width
        drawCircle(disc, w / 2)
        val p = Path().apply {
            moveTo(w * 0.27f, w * 0.70f)
            lineTo(w * 0.37f, w * 0.32f)
            lineTo(w * 0.50f, w * 0.58f)
            lineTo(w * 0.63f, w * 0.32f)
            lineTo(w * 0.73f, w * 0.70f)
        }
        drawPath(p, ink, style = Stroke(w * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun Wordmark(size: Int = 26) {
    Text("ELIORA", color = Fg, fontSize = size.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp)
}

@Composable
fun Splash(onDone: () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        a.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        delay(900)
        onDone()
    }
    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0B0D0A), Color(0xFF1E2B08))))
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(Color(0x555C7A0C), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.88f), radius = size.width
                    )
                )
            }
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier.graphicsLayer { alpha = a.value; scaleX = 0.88f + 0.12f * a.value; scaleY = 0.88f + 0.12f * a.value },
            verticalAlignment = Alignment.CenterVertically
        ) {
            EMark(56.dp)
            Spacer(Modifier.width(10.dp))
            Wordmark(36)
        }
    }
}
