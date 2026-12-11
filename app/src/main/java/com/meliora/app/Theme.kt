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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.gestures.detectDragGestures

val DEFAULT_ACCENT: Int = 0xFFC8F31D.toInt()

object ThemeState {
    var accent by mutableStateOf(Color(0xFFC8F31D))
    var yt by mutableStateOf(false)
}

/** The accent colour the person picked in Settings (reads state, so everything using it recolours live). */
val YtRed = Color(0xFFE5232B)
val Lime: Color get() = if (ThemeState.yt) YtRed else ThemeState.accent
/** Text/icon colour that stays readable on top of the accent. */
val OnLime: Color get() = if (Lime.luminance() > 0.45f) Color.Black else Color.White

fun mix(a: Color, b: Color, t: Float): Color = lerp(a, b, t)
fun tint(alpha: Float): Color {
    val c = ThemeState.accent
    return Color(c.red * 0.55f, c.green * 0.55f, c.blue * 0.55f, alpha)
}
/** Background glow: the accent in local mode, red in YouTube Music mode. */
fun glow(alpha: Float): Color =
    if (ThemeState.yt) Color(0.9f * 0.6f, 0.14f * 0.6f, 0.17f * 0.6f, alpha * 1.6f) else tint(alpha)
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
            listOf(glow(0.08f), Color.Transparent),
            center = Offset(size.width * 0.95f, size.height * 0.92f), radius = size.width * 1.15f
        )
    )
    drawRect(
        Brush.radialGradient(
            listOf(glow(0.04f), Color.Transparent),
            center = Offset(size.width * 0.05f, size.height * 0.02f), radius = size.width * 0.9f
        )
    )
}

@Composable
fun EMark(sz: Dp) {
    Image(painterResource(R.drawable.logo_white), null, Modifier.size(sz))
}

@Composable
fun Wordmark(size: Int = 26) {
    Text("ELIORA", color = Fg, fontSize = size.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp)
}

/** The M mark acts as the first letter, so the gap to ELIORA is kept tight: reads "MELIORA". */
@Composable
fun LogoLockup(mark: Dp, text: Int, markModifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(markModifier) { EMark(mark) }
        Spacer(Modifier.width(2.dp))
        Wordmark(text)
    }
}

@Composable
fun Splash(onDone: () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        a.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 90f))
        delay(800)
        onDone()
    }
    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0B0D0A), mix(Color(0xFF0B0D0A), Lime, 0.04f))))
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(glow(0.08f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.88f), radius = size.width
                    )
                )
            }
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier.graphicsLayer {
                alpha = a.value.coerceIn(0f, 1f)
                val sc = 0.6f + 0.4f * a.value
                scaleX = sc; scaleY = sc
            },
            verticalAlignment = Alignment.CenterVertically
        ) {
            LogoLockup(58.dp, 36, Modifier.graphicsLayer { rotationZ = (1f - a.value) * -40f })
        }
    }
}
