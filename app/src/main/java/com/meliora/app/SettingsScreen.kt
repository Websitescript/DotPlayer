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
        drawRoundRect(OnLime, Offset(w * 0.465f, h * 0.9f), Size(w * 0.026f, h * 0.03f), CornerRadius(2f))
        drawRoundRect(OnLime, Offset(w * 0.51f, h * 0.9f), Size(w * 0.026f, h * 0.03f), CornerRadius(2f))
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
        val d = mix(Color(0xFF0E0F0D), Lime, 0.25f)
        val l = mix(Color(0xFF0E0F0D), Lime, 0.45f)
        drawCircle(
            Brush.sweepGradient(listOf(d, l, d, l, d), c),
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
            Brush.horizontalGradient(listOf(mix(Lime, Color.Black, 0.25f), Lime, mix(Lime, Color.White, 0.45f)), w * 0.1f, w * 0.45f),
            Offset(w * 0.1f, h * 0.775f), Size(w * 0.35f, 6f), CornerRadius(3f)
        )
        drawCircle(Color.White, 7f, Offset(w * 0.45f, h * 0.775f + 3f))
        drawCircle(Lime, w * 0.095f, Offset(w * 0.5f, h * 0.9f))
        drawRoundRect(OnLime, Offset(w * 0.465f, h * 0.885f), Size(w * 0.026f, h * 0.03f), CornerRadius(2f))
        drawRoundRect(OnLime, Offset(w * 0.51f, h * 0.885f), Size(w * 0.026f, h * 0.03f), CornerRadius(2f))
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
fun ColorPicker(initial: Color, onApply: (Color) -> Unit) {
    val hsv0 = remember(initial) { FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toArgb(), it) } }
    var h by remember(initial) { mutableFloatStateOf(hsv0[0]) }
    var s by remember(initial) { mutableFloatStateOf(hsv0[1]) }
    var v by remember(initial) { mutableFloatStateOf(hsv0[2]) }
    val cur = Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))
    val hueColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(h, 1f, 1f)))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Card).padding(14.dp)) {
        Canvas(
            Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(14.dp))
                .pointerInput(Unit) {
                    detectTapGestures { o ->
                        s = (o.x / size.width).coerceIn(0f, 1f)
                        v = 1f - (o.y / size.height).coerceIn(0f, 1f)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { ch, _ ->
                        s = (ch.position.x / size.width).coerceIn(0f, 1f)
                        v = 1f - (ch.position.y / size.height).coerceIn(0f, 1f)
                    }
                }
        ) {
            drawRect(Brush.horizontalGradient(listOf(Color.White, hueColor)))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val p = Offset(s * this.size.width, (1f - v) * this.size.height)
            drawCircle(Color.White, 11.dp.toPx(), p, style = Stroke(3.dp.toPx()))
            drawCircle(cur, 8.dp.toPx(), p)
        }
        Spacer(Modifier.height(14.dp))
        Canvas(
            Modifier.fillMaxWidth().height(28.dp).clip(CircleShape)
                .pointerInput(Unit) { detectTapGestures { o -> h = (o.x / size.width).coerceIn(0f, 1f) * 359.9f } }
                .pointerInput(Unit) { detectDragGestures { ch, _ -> h = (ch.position.x / size.width).coerceIn(0f, 1f) * 359.9f } }
        ) {
            drawRect(Brush.horizontalGradient((0..6).map { Color(android.graphics.Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f))) }))
            val x = (h / 359.9f).coerceIn(0f, 1f) * this.size.width
            drawCircle(Color.White, 12.dp.toPx(), Offset(x.coerceIn(12.dp.toPx(), this.size.width - 12.dp.toPx()), this.size.height / 2), style = Stroke(3.dp.toPx()))
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(cur).border(1.dp, Faint, CircleShape))
            Spacer(Modifier.width(12.dp))
            Text("#%06X".format(cur.toArgb() and 0xFFFFFF), color = Fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(
                "APPLY", color = if (cur.luminance() > 0.45f) Color.Black else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.bounceClick { onApply(cur) }.clip(CircleShape).background(cur).padding(horizontal = 22.dp, vertical = 11.dp)
            )
        }
    }
}

@Composable
fun SwatchRow(onPick: (Color) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ICON_PRESETS.forEach { p ->
            val on = ThemeState.accent == p.c
            Box(
                Modifier.bounceClick { onPick(p.c) }.size(44.dp).clip(CircleShape).background(p.c)
                    .then(if (on) Modifier.border(3.dp, Color.White, CircleShape) else Modifier),
                contentAlignment = Alignment.Center
            ) { if (on) Ico(Ic.Check, 20.dp, if (p.c.luminance() > 0.45f) Color.Black else Color.White) }
        }
    }
}

@Composable
fun ToggleRow(label: String, sub: String, on: Boolean, onToggle: () -> Unit) {
    val x by animateDpAsState(if (on) 20.dp else 0.dp, tween(200), label = "knob")
    val track by animateColorAsState(if (on) Lime else Faint, tween(200), label = "track")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Card).clickable(onClick = onToggle).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = Fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(sub, color = Dim, fontSize = 12.sp)
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.width(50.dp).height(30.dp).clip(CircleShape).background(track).padding(3.dp)) {
            Box(Modifier.offset(x = x).size(24.dp).clip(CircleShape).background(Color.White))
        }
    }
}

@Composable
fun SettingsScreen(settings: AppSettings, ctl: Ctl, onLogin: () -> Unit = {}, onSync: () -> Unit = {}, onExport: () -> Unit = {}) {
    val ctx = LocalContext.current
    val applyColor: (Color) -> Unit = { c0 ->
        // very dark colours would disappear on the dark background, so lift them a little
        val c = if (c0.luminance() < 0.1f) mix(c0, Color.White, 0.35f) else c0
        settings.chooseAccent(c)
        if (settings.iconFollows) applyLauncherIcon(ctx, c)
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Text("Settings", color = Fg, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 18.dp, bottom = 18.dp))

        Text("THEME COLOR", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        SwatchRow(applyColor)
        Spacer(Modifier.height(14.dp))
        ColorPicker(ThemeState.accent, applyColor)
        Spacer(Modifier.height(12.dp))
        ToggleRow(
            "Change app icon too", "Switches the launcher icon to the closest matching color", settings.iconFollows
        ) {
            settings.chooseIconFollow(!settings.iconFollows)
            if (settings.iconFollows) applyLauncherIcon(ctx, ThemeState.accent)
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionPill(Ic.Plus, "EXACT-COLOR ICON ON HOME SCREEN", false) {
                if (!pinExactIcon(ctx, ThemeState.accent)) toast(ctx, "This launcher can't add icons from apps")
            }
            ActionPill(Ic.Close, "RESET", false) { applyColor(Color(DEFAULT_ACCENT)) }
        }
        Text(
            "The app icon switches between 8 built-in colors. For the exact color you picked, add an extra icon to your home screen.",
            color = Dim, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp)
        )

        Spacer(Modifier.height(28.dp))
        Text("PLAYBACK", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        ToggleRow(
            "Random songs after the list ends", "When repeat is off, keeps playing random songs until you pause", ctl.autoRandom
        ) { ctl.changeAutoRandom(!ctl.autoRandom) }

        Spacer(Modifier.height(28.dp))
        YtAccountSection(onLogin, onSync)

        Spacer(Modifier.height(28.dp))
        Text("BACKUP", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text("Saves all your playlists (local and YT Music), favorites and saved artists as a JSON file.", color = Dim, fontSize = 12.sp)
        Spacer(Modifier.height(12.dp))
        ActionPill(Ic.Down, "EXPORT PLAYLISTS (JSON)", true) { onExport() }

        Spacer(Modifier.height(28.dp))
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
                Text("Version 1.8 · plays music stored on your phone", color = Dim, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
