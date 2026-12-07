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

@Composable
fun PreviewImage() {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(Color(0xFF1B6A86), Color(0xFF14405E), Color(0xFF0E0F0D)), 0f, h))
        drawCircle(Color(0x55FFFFFF), w * 0.17f, Offset(w * 0.5f, h * 0.27f))
        drawRoundRect(Color(0x33FFFFFF), Offset(w * 0.16f, h * 0.41f), Size(w * 0.68f, h * 0.32f), CornerRadius(w * 0.3f))
        drawRoundRect(Color(0xE60E0F0D), Offset(0f, h * 0.62f), Size(w, h * 0.38f), CornerRadius(w * 0.1f))
        drawRoundRect(Color.White, Offset(w * 0.1f, h * 0.665f), Size(w * 0.45f, h * 0.022f), CornerRadius(4f))
        drawRoundRect(Color(0x88FFFFFF), Offset(w * 0.1f, h * 0.705f), Size(w * 0.3f, h * 0.016f), CornerRadius(4f))
        drawCircle(Heart, w * 0.035f, Offset(w * 0.86f, h * 0.68f))
        val n = 22
        val step = (w * 0.8f) / n
        for (i in 0 until n) {
            val bh = h * (0.02f + 0.05f * abs(sin(i * 1.3f)))
            drawRoundRect(if (i < 10) Lime else Color(0x88FFFFFF), Offset(w * 0.1f + step * i, h * 0.80f - bh / 2), Size(step * 0.5f, bh), CornerRadius(2f))
        }
        drawCircle(Lime, w * 0.095f, Offset(w * 0.5f, h * 0.915f))
        drawRoundRect(Color.Black, Offset(w * 0.465f, h * 0.9f), Size(w * 0.026f, h * 0.03f), CornerRadius(2f))
        drawRoundRect(Color.Black, Offset(w * 0.51f, h * 0.9f), Size(w * 0.026f, h * 0.03f), CornerRadius(2f))
        drawCircle(Color(0x88FFFFFF), w * 0.025f, Offset(w * 0.14f, h * 0.915f))
        drawCircle(Color(0x88FFFFFF), w * 0.025f, Offset(w * 0.86f, h * 0.915f))
    }
}

@Composable
fun PreviewDisc() {
    Canvas(Modifier.fillMaxSize().background(Bg)) {
        val w = size.width
        val h = size.height
        val c = Offset(w * 0.5f, h * 0.34f)
        drawCircle(
            Brush.sweepGradient(listOf(Color(0xFF2A3A10), Color(0xFF5A7A1A), Color(0xFF2A3A10), Color(0xFF5A7A1A), Color(0xFF2A3A10)), c),
            w * 0.37f, c
        )
        for (k in 1..4) drawCircle(Color(0x14FFFFFF), w * (0.12f + k * 0.065f), c, style = Stroke(1f))
        drawCircle(Color(0xFF1B1B1B), w * 0.075f, c)
        drawCircle(Color(0xFFBDBDBD), w * 0.075f, c, style = Stroke(2.5f))
        drawCircle(Color.Black, w * 0.04f, c)
        drawRoundRect(Color.White, Offset(w * 0.1f, h * 0.665f), Size(w * 0.5f, h * 0.022f), CornerRadius(4f))
        drawRoundRect(Color(0x88FFFFFF), Offset(w * 0.1f, h * 0.705f), Size(w * 0.3f, h * 0.016f), CornerRadius(4f))
        drawRoundRect(Faint, Offset(w * 0.1f, h * 0.775f), Size(w * 0.8f, 6f), CornerRadius(3f))
        drawRoundRect(
            Brush.horizontalGradient(listOf(Color(0xFF9BC40F), Lime, Color(0xFFEAFF7A)), w * 0.1f, w * 0.45f),
            Offset(w * 0.1f, h * 0.775f), Size(w * 0.35f, 6f), CornerRadius(3f)
        )
        drawCircle(Color.White, 7f, Offset(w * 0.45f, h * 0.775f + 3f))
        drawCircle(Lime, w * 0.095f, Offset(w * 0.5f, h * 0.9f))
        drawRoundRect(Color.Black, Offset(w * 0.465f, h * 0.885f), Size(w * 0.026f, h * 0.03f), CornerRadius(2f))
        drawRoundRect(Color.Black, Offset(w * 0.51f, h * 0.885f), Size(w * 0.026f, h * 0.03f), CornerRadius(2f))
        drawCircle(Color(0x88FFFFFF), w * 0.025f, Offset(w * 0.14f, h * 0.9f))
        drawCircle(Color(0x88FFFFFF), w * 0.025f, Offset(w * 0.86f, h * 0.9f))
    }
}

@Composable
fun StyleCard(selected: Boolean, label: String, sub: String, modifier: Modifier, onClick: () -> Unit, preview: @Composable () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(24.dp)).background(Card)
            .border(2.dp, if (selected) Lime else Faint, RoundedCornerShape(24.dp))
            .clickable(onClick = onClick).padding(10.dp)
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.5f).clip(RoundedCornerShape(16.dp))) { preview() }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, color = Fg, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(sub, color = Dim, fontSize = 11.sp)
            }
            CheckDot(selected)
        }
    }
}

@Composable
fun SettingsScreen(settings: AppSettings) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Text("Settings", color = Fg, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 18.dp, bottom = 18.dp))
        Text("NOW PLAYING STYLE", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            StyleCard(settings.npStyle == "image", "Image", "Big artwork + waveform", Modifier.weight(1f), { settings.chooseStyle("image") }) { PreviewImage() }
            StyleCard(settings.npStyle == "disc", "Disc player", "Spinning CD + line", Modifier.weight(1f), { settings.chooseStyle("disc") }) { PreviewDisc() }
        }
        Text("Pick how the Now Playing screen looks. It changes right away.", color = Dim, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp))
        Spacer(Modifier.height(28.dp))
        Text("ABOUT", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            EMark(40.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Meliora", color = Fg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("Version 1.2 · plays music stored on your phone", color = Dim, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
