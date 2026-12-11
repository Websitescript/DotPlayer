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
fun PlayButton(ctl: Ctl, box: Dp) {
    val t = rememberInfiniteTransition(label = "pulse")
    val ring by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "ring")
    Box(Modifier.size(box + 28.dp), contentAlignment = Alignment.Center) {
        if (ctl.playing) {
            Canvas(Modifier.fillMaxSize()) {
                val r = this.size.minDimension / 2
                val base = box.toPx() / 2
                drawCircle(Lime.copy(alpha = (1f - ring) * 0.35f), base + (r - base) * ring)
            }
        }
        Box(Modifier.bounceClick { ctl.toggle() }.size(box).clip(CircleShape).background(Lime), contentAlignment = Alignment.Center) {
            Crossfade(ctl.playing, animationSpec = tween(180), label = "pp") { p ->
                Ico(if (p) Ic.Pause else Ic.Play, box * 0.43f, OnLime)
            }
        }
    }
}

@Composable
fun Controls(ctl: Ctl) {
    val soft = Color(0xB3FFFFFF)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        IconBtn(Ic.Shuffle, 48.dp, if (ctl.shuffle) Lime else soft, icon = 24.dp) { ctl.toggleShuffle() }
        IconBtn(Ic.Prev, 56.dp, Fg, icon = 28.dp) { ctl.prev() }
        PlayButton(ctl, 72.dp)
        IconBtn(Ic.Next, 56.dp, Fg, icon = 28.dp) { ctl.next() }
        IconBtn(
            if (ctl.repeat == Player.REPEAT_MODE_ONE) Ic.RepeatOne else Ic.Repeat, 48.dp,
            if (ctl.repeat == Player.REPEAT_MODE_OFF) soft else Lime, icon = 24.dp
        ) { ctl.cycleRepeat() }
    }
}

@Composable
fun Waveform(seed: Long, pos: Long, dur: Long, onSeek: (Long) -> Unit) {
    val bars = remember(seed) {
        val r = java.util.Random(seed * 7919L + 13L)
        FloatArray(64) { i -> (0.2f + 0.8f * r.nextFloat()) * (0.55f + 0.45f * abs(sin(i * 0.2f))) }
    }
    val grow = remember(seed) { Animatable(0f) }
    LaunchedEffect(seed) { grow.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
    var drag by remember { mutableStateOf<Float?>(null) }
    val frac = drag ?: if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
    Canvas(
        Modifier.fillMaxWidth().height(64.dp)
            .pointerInput(dur) { detectTapGestures { o -> if (dur > 0) onSeek((o.x / size.width * dur).toLong()) } }
            .pointerInput(dur) {
                detectHorizontalDragGestures(
                    onDragEnd = { drag?.let { onSeek((it * dur).toLong()) }; drag = null },
                    onDragCancel = { drag = null }
                ) { ch, _ -> drag = (ch.position.x / size.width).coerceIn(0f, 1f) }
            }
    ) {
        val n = bars.size
        val step = this.size.width / n
        val bw = step * 0.5f
        val played = frac * n
        for (i in 0 until n) {
            val h = this.size.height * bars[i] * grow.value
            drawRoundRect(
                if (i < played) Lime else Color(0x99FFFFFF),
                Offset(step * i + (step - bw) / 2, (this.size.height - h) / 2), Size(bw, h), CornerRadius(bw / 2)
            )
        }
    }
}

@Composable
fun SeekBar(pos: Long, dur: Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
    var drag by remember { mutableStateOf<Float?>(null) }
    val frac = drag ?: if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
    Canvas(
        modifier.height(36.dp).fillMaxWidth().pointerInput(dur) {
            detectHorizontalDragGestures(
                onDragEnd = { drag?.let { onSeek((it * dur).toLong()) }; drag = null },
                onDragCancel = { drag = null }
            ) { ch, _ -> drag = (ch.position.x / size.width).coerceIn(0f, 1f) }
        }
    ) {
        val h = 5.dp.toPx()
        val y = this.size.height / 2
        val w = this.size.width
        drawRoundRect(Faint, Offset(0f, y - h / 2), Size(w, h), CornerRadius(h / 2))
        val fw = (w * frac).coerceAtLeast(h)
        drawRoundRect(
            Brush.horizontalGradient(listOf(mix(Lime, Color.Black, 0.25f), Lime, mix(Lime, Color.White, 0.45f)), startX = 0f, endX = fw),
            Offset(0f, y - h / 2), Size(fw, h), CornerRadius(h / 2)
        )
        val r = (if (drag != null) 8.dp else 6.dp).toPx()
        drawCircle(Color.White, r, Offset(fw.coerceIn(r, w - r), y))
    }
}

@Composable
fun Disc(uri: Uri?, ctl: Ctl, outer: Dp) {
    Box(Modifier.size(outer), contentAlignment = Alignment.Center) {
        Crossfade(uri, animationSpec = tween(450), label = "disc") { u ->
            Art(u, outer, Modifier.graphicsLayer { rotationZ = ctl.angle }, CircleShape)
        }
        Canvas(Modifier.size(outer)) {
            val r = this.size.minDimension / 2
            for (k in 1..6) drawCircle(Color.White.copy(alpha = 0.06f), r * (0.34f + k * 0.095f), style = Stroke(1.dp.toPx()))
            drawCircle(
                brush = Brush.sweepGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.22f), Color.Transparent, Color.Transparent, Color.White.copy(alpha = 0.16f), Color.Transparent)),
                radius = r
            )
            drawCircle(Color(0xFF1B1B1B), r * 0.2f)
            drawCircle(Color(0xFFBDBDBD), r * 0.2f, style = Stroke(r * 0.035f))
            drawCircle(Color.Black, r * 0.11f)
            drawCircle(Faint, r, style = Stroke(1.5.dp.toPx()))
        }
    }
}

@Composable
fun TitleBlock(ctl: Ctl, favs: Favs) {
    val m = ctl.item
    val id = m?.mediaId?.toLongOrNull()
    val fav = id != null && favs.has(id)
    val pop = remember { Animatable(1f) }
    LaunchedEffect(fav) {
        if (fav) { pop.animateTo(1.4f, tween(120)); pop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 300f)) }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(
            targetState = m,
            modifier = Modifier.weight(1f),
            transitionSpec = { (slideInVertically(tween(320)) { it / 3 } + fadeIn(tween(320))) togetherWith (slideOutVertically(tween(200)) { -it / 3 } + fadeOut(tween(200))) },
            label = "title"
        ) { item ->
            Column {
                Text(item?.mediaMetadata?.title?.toString() ?: "", color = Fg, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(item?.mediaMetadata?.artist?.toString() ?: "", color = Color(0xB3FFFFFF), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Box(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }) {
            IconBtn(if (fav) Ic.HeartFill else Ic.Heart, 48.dp, if (fav) Heart else Fg, icon = 27.dp) { if (id != null) favs.toggle(id) }
        }
    }
}

@Composable
fun TimesRow(ctl: Ctl) {
    Row(Modifier.fillMaxWidth()) {
        Text(fmt(ctl.pos), color = Lime, fontSize = 12.sp)
        Spacer(Modifier.weight(1f))
        Text(fmt(ctl.dur), color = Dim, fontSize = 12.sp)
    }
}

@Composable
fun NpImage(ctl: Ctl, favs: Favs, onClose: () -> Unit, onMenu: () -> Unit) {
    val m = ctl.item
    val id = m?.mediaId?.toLongOrNull()
    Box(Modifier.fillMaxSize()) {
        Crossfade(id, animationSpec = tween(500), label = "art") { cid -> ArtBox(cid?.let(::songUri), Modifier.fillMaxSize(), px = 900) }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color(0x99000000), 0.22f to Color.Transparent, 0.5f to Color.Transparent,
                    0.74f to Color(0xE60E0F0D), 1f to Bg
                )
            )
        )
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(Ic.Down, 44.dp, icon = 24.dp, onClick = onClose)
                Text(
                    m?.mediaMetadata?.title?.toString() ?: "", color = Fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                IconBtn(Ic.More, 44.dp, icon = 24.dp, onClick = onMenu)
            }
            Spacer(Modifier.weight(1f))
            TitleBlock(ctl, favs)
            Spacer(Modifier.height(14.dp))
            Waveform(id ?: 0L, ctl.pos, ctl.dur) { ctl.seek(it) }
            TimesRow(ctl)
            Spacer(Modifier.height(14.dp))
            Controls(ctl)
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
fun NpDisc(ctl: Ctl, favs: Favs, onClose: () -> Unit, onMenu: () -> Unit) {
    val id = ctl.item?.mediaId?.toLongOrNull()
    Column(
        Modifier.fillMaxSize().backdrop().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Ic.Down, 44.dp, border = true, icon = 24.dp, onClick = onClose)
            Spacer(Modifier.weight(1f))
            Text("NOW PLAYING", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            IconBtn(Ic.More, 44.dp, border = true, icon = 22.dp, onClick = onMenu)
        }
        Spacer(Modifier.weight(1f))
        Disc(id?.let(::songUri), ctl, 296.dp)
        Spacer(Modifier.weight(1f))
        TitleBlock(ctl, favs)
        Spacer(Modifier.height(10.dp))
        SeekBar(ctl.pos, ctl.dur, { ctl.seek(it) })
        TimesRow(ctl)
        Spacer(Modifier.height(16.dp))
        Controls(ctl)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun NowPlaying(
    ctl: Ctl, favs: Favs, style: String, onClose: () -> Unit,
    onAdd: () -> Unit, onQueue: () -> Unit, onSleep: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Bg).pointerInput(Unit) { detectTapGestures { } }) {
        if (style == "disc") NpDisc(ctl, favs, onClose) { menu = true }
        else NpImage(ctl, favs, onClose) { menu = true }
    }
    if (menu) {
        Sheet({ menu = false }) {
            Text("NOW PLAYING", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
            MenuRow(Ic.Queue, "QUEUE") { menu = false; onQueue() }
            MenuRow(Ic.Timer, if (SleepTimer.active) "SLEEP TIMER (ON)" else "SLEEP TIMER") { menu = false; onSleep() }
            MenuRow(Ic.PlaylistAdd, "ADD TO PLAYLIST") { menu = false; onAdd() }
            MenuRow(Ic.Shuffle, if (ctl.autoRandom) "RANDOM SONGS AFTER END: ON" else "RANDOM SONGS AFTER END: OFF", if (ctl.autoRandom) Lime else Fg) {
                ctl.changeAutoRandom(!ctl.autoRandom); menu = false
            }
            val curId = ctl.item?.mediaId?.toLongOrNull()
            if (curId != null && curId < 0) {
                val a = Yt.splitArtists(ctl.item?.mediaMetadata?.artist?.toString() ?: "").firstOrNull()
                if (a != null) {
                    val saved = remember(Yt.version, a) { Yt.isArtistSaved(a) }
                    MenuRow(if (saved) Ic.Close else Ic.Plus, (if (saved) "REMOVE ARTIST: " else "SAVE ARTIST: ") + a.uppercase(), if (saved) Danger else Fg) {
                        if (saved) Yt.removeArtist(a) else Yt.saveArtist(a, curId); menu = false
                    }
                }
            }
            MenuRow(Ic.Close, "CLOSE SONG", Danger) { menu = false; onClose(); ctl.closeSong() }
        }
    }
}

@Composable
fun QueueScreen(ctl: Ctl, onClose: () -> Unit) {
    var edit by remember { mutableStateOf(false) }
    val q = ctl.queue
    val state = rememberLazyListState()
    LaunchedEffect(Unit) { state.scrollToItem((ctl.index - 1).coerceAtLeast(0)) }
    Column(Modifier.fillMaxSize().backdrop().pointerInput(Unit) { detectTapGestures { } }.statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(start = 14.dp, end = 20.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Ic.Down, 46.dp, border = true, icon = 24.dp, onClick = onClose)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Queue", color = Fg, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Text("${q.size} tracks", color = Dim, fontSize = 12.sp)
            }
            ActionPill(Ic.Reorder, if (edit) "DONE" else "EDIT", edit) { edit = !edit }
        }
        Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
            ActionPill(Ic.Trash, "CLEAR UPCOMING", false) { ctl.clearUpcoming() }
        }
        if (q.isEmpty()) EmptyHint("Queue is empty.\nPlay a song or use PLAY NEXT.")
        LazyColumn(Modifier.weight(1f), state = state) {
            itemsIndexed(q) { i, m ->
                val cur = i == ctl.index
                Row(
                    Modifier.fillMaxWidth().clickable { if (!edit) ctl.jump(i) }.padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Art(m.mediaId.toLongOrNull()?.let(::songUri), 46.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(m.mediaMetadata.title?.toString() ?: "", color = if (cur) Lime else Fg, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (cur) "NOW PLAYING" else m.mediaMetadata.artist?.toString() ?: "", color = Dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (edit) {
                        IconBtn(Ic.Up, 36.dp, if (i > 0) Fg else Faint, border = true, icon = 17.dp) { ctl.moveInQueue(i, -1) }
                        Spacer(Modifier.width(6.dp))
                        IconBtn(Ic.Down, 36.dp, if (i < q.size - 1) Fg else Faint, border = true, icon = 17.dp) { ctl.moveInQueue(i, 1) }
                        Spacer(Modifier.width(6.dp))
                        IconBtn(Ic.Close, 36.dp, Danger, border = true, icon = 15.dp) { ctl.removeAt(i) }
                    } else if (cur) Eq(ctl.playing)
                }
            }
        }
    }
}
