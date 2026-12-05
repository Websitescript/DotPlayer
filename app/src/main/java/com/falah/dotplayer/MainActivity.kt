package com.falah.dotplayer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Size
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val Red = Color(0xFFD71921)
val Fg = Color.White
val Dim = Color(0xFF7A7A7A)
val Faint = Color(0xFF2A2A2A)
val Card = Color(0xFF111111)
val Mono = FontFamily.Monospace

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val ctl = Ctl(applicationContext)
        setContent { App(ctl) }
    }
}

private fun audioPerm() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
private fun hasPerm(c: Context) = ContextCompat.checkSelfPermission(c, audioPerm()) == PackageManager.PERMISSION_GRANTED

fun fmt(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }

@Composable
fun App(ctl: Ctl) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(hasPerm(ctx)) }
    var songs by remember { mutableStateOf(emptyList<Song>()) }
    var open by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted = hasPerm(ctx) }

    LaunchedEffect(Unit) {
        if (!granted || Build.VERSION.SDK_INT >= 33) {
            val p = mutableListOf(audioPerm())
            if (Build.VERSION.SDK_INT >= 33) p.add(Manifest.permission.POST_NOTIFICATIONS)
            launcher.launch(p.toTypedArray())
        }
    }
    LaunchedEffect(granted) { if (granted) songs = withContext(Dispatchers.IO) { loadSongs(ctx) } }
    LaunchedEffect(ctl.playing) { while (ctl.playing) { ctl.tick(); delay(250) } }
    BackHandler(open) { open = false }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (!granted) {
            Column(Modifier.fillMaxSize().statusBarsPadding().padding(32.dp), verticalArrangement = Arrangement.Center) {
                Text("MUSIC", color = Fg, fontFamily = Mono, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Text("Allow access to audio files to see your library.", color = Dim, fontFamily = Mono, fontSize = 14.sp)
                Spacer(Modifier.height(24.dp))
                Pill("GRANT ACCESS", true) { launcher.launch(arrayOf(audioPerm())) }
            }
        } else {
            Library(songs, ctl) { open = true }
        }
        AnimatedVisibility(open, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            NowPlaying(ctl) { open = false }
        }
    }
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text, fontFamily = Mono, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        color = if (selected) Color.Black else Fg,
        modifier = Modifier.clip(CircleShape)
            .then(if (selected) Modifier.background(Fg) else Modifier.border(1.dp, Faint, CircleShape))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
fun Art(uri: Uri?, size: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, uri) {
        value = if (uri == null || Build.VERSION.SDK_INT < 29) null else withContext(Dispatchers.IO) {
            runCatching {
                val px = (size.value * 3).toInt().coerceIn(96, 720)
                ctx.contentResolver.loadThumbnail(uri, Size(px, px), null).asImageBitmap()
            }.getOrNull()
        }
    }
    Box(modifier.size(size).clip(CircleShape).background(Card), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Canvas(Modifier.fillMaxSize(0.5f)) {
            val step = this.size.width / 4
            for (x in 0..4) for (y in 0..4) drawCircle(Faint, step * 0.14f, Offset(x * step, y * step))
        }
    }
}

@Composable
fun Library(songs: List<Song>, ctl: Ctl, onOpen: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var group by remember { mutableStateOf<String?>(null) }
    var q by remember { mutableStateOf("") }
    BackHandler(group != null) { group = null }

    val groups = remember(songs, tab) {
        if (tab == 0) emptyList() else songs.groupBy { if (tab == 1) it.album else it.artist }.toList().sortedBy { it.first.lowercase() }
    }
    val shown = when {
        tab == 0 -> songs.filter { q.isBlank() || it.title.contains(q, true) || it.artist.contains(q, true) }
        group != null -> songs.filter { (if (tab == 1) it.album else it.artist) == group }
        else -> emptyList()
    }
    val curId = ctl.item?.mediaId

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Text(
            buildAnnotatedString { append("music"); withStyle(SpanStyle(color = Red)) { append(".") } },
            color = Fg, fontFamily = Mono, fontSize = 40.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 24.dp, top = 20.dp, bottom = 12.dp)
        )
        Row(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("SONGS", "ALBUMS", "ARTISTS").forEachIndexed { i, t -> Pill(t, tab == i) { tab = i; group = null } }
        }
        Spacer(Modifier.height(12.dp))
        if (tab == 0) {
            BasicTextField(
                q, { q = it }, singleLine = true, cursorBrush = SolidColor(Red),
                textStyle = TextStyle(color = Fg, fontFamily = Mono, fontSize = 14.sp),
                modifier = Modifier.padding(horizontal = 24.dp).fillMaxWidth().clip(CircleShape).background(Card).padding(horizontal = 18.dp, vertical = 12.dp),
                decorationBox = { inner -> if (q.isEmpty()) Text("search", color = Dim, fontFamily = Mono, fontSize = 14.sp); inner() }
            )
            Spacer(Modifier.height(8.dp))
        } else if (group != null) {
            Text("← $group", color = Red, fontFamily = Mono, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { group = null }.padding(horizontal = 24.dp, vertical = 8.dp))
        }

        LazyColumn(Modifier.weight(1f)) {
            if (tab != 0 && group == null) {
                items(groups) { (name, list) ->
                    Row(Modifier.fillMaxWidth().clickable { group = name }.padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Art(list.first().uri, 48.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(name, color = Fg, fontFamily = Mono, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${list.size} tracks", color = Dim, fontFamily = Mono, fontSize = 12.sp)
                        }
                    }
                }
            } else {
                items(shown.size) { i ->
                    val s = shown[i]
                    val cur = s.id.toString() == curId
                    Row(Modifier.fillMaxWidth().clickable { ctl.play(shown, i); onOpen() }.padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Art(s.uri, 48.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.title, color = if (cur) Red else Fg, fontFamily = Mono, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(s.artist, color = Dim, fontFamily = Mono, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(fmt(s.durationMs), color = Dim, fontFamily = Mono, fontSize = 12.sp)
                    }
                }
            }
        }

        val it = ctl.item
        if (it != null) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(40.dp)).background(Card)
                    .clickable(onClick = onOpen).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Art(it.mediaId.toLongOrNull()?.let(::songUri), 44.dp)
                Spacer(Modifier.width(12.dp))
                Text(it.mediaMetadata.title?.toString() ?: "", color = Fg, fontFamily = Mono, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Glyph(if (ctl.playing) "❚❚" else "▶", 44.dp, Red) { ctl.toggle() }
                Glyph("▶▶", 44.dp, Fg) { ctl.next() }
            }
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
fun Glyph(text: String, size: Dp, color: Color, fill: Color? = null, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).then(if (fill != null) Modifier.background(fill) else Modifier).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = color, fontFamily = Mono, fontSize = (size.value * 0.3f).sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun DotBar(pos: Long, dur: Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
    var drag by remember { mutableStateOf<Float?>(null) }
    val frac = drag ?: if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
    Canvas(
        modifier.height(36.dp).fillMaxWidth()
            .pointerInput(dur) { detectTapGestures { o -> onSeek((o.x / size.width * dur).toLong()) } }
            .pointerInput(dur) {
                detectHorizontalDragGestures(
                    onDragEnd = { drag?.let { onSeek((it * dur).toLong()) }; drag = null },
                    onDragCancel = { drag = null }
                ) { ch, _ -> drag = (ch.position.x / size.width).coerceIn(0f, 1f) }
            }
    ) {
        val n = 44
        val step = size.width / n
        val head = (frac * (n - 1)).toInt()
        for (i in 0 until n) {
            val on = i <= head
            val r = if (i == head) 5.dp.toPx() else 3.dp.toPx()
            drawCircle(if (i == head) Red else if (on) Fg else Faint, r, Offset(step * (i + 0.5f), size.height / 2))
        }
    }
}

@Composable
fun NowPlaying(ctl: Ctl, onClose: () -> Unit) {
    val it = ctl.item
    val rot by rememberInfiniteTransition(label = "r").animateFloat(0f, 360f, infiniteRepeatable(tween(60000, easing = LinearEasing), RepeatMode.Restart), label = "rot")
    Column(
        Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Glyph("↓", 44.dp, Fg) { onClose() }
            Spacer(Modifier.weight(1f))
            Text("NOW PLAYING", color = Dim, fontFamily = Mono, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.size(44.dp))
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(310.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().rotate(rot)) {
                val n = 72
                val rad = size.minDimension / 2 - 8.dp.toPx()
                for (i in 0 until n) {
                    val a = i * 2 * PI / n
                    val big = i % 6 == 0
                    drawCircle(if (big) Red else Faint, (if (big) 3.5f else 2.2f).dp.toPx(), center + Offset((cos(a) * rad).toFloat(), (sin(a) * rad).toFloat()))
                }
            }
            Art(it?.mediaId?.toLongOrNull()?.let(::songUri), 240.dp)
        }
        Spacer(Modifier.weight(1f))
        Text(it?.mediaMetadata?.title?.toString() ?: "", color = Fg, fontFamily = Mono, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
        Text(it?.mediaMetadata?.artist?.toString() ?: "", color = Dim, fontFamily = Mono, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
        Spacer(Modifier.height(16.dp))
        DotBar(ctl.pos, ctl.dur, { ctl.seek(it) })
        Row(Modifier.fillMaxWidth()) {
            Text(fmt(ctl.pos), color = Dim, fontFamily = Mono, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Text(fmt(ctl.dur), color = Dim, fontFamily = Mono, fontSize = 12.sp)
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Glyph("⇄", 48.dp, if (ctl.shuffle) Red else Dim) { ctl.toggleShuffle() }
            Glyph("◀◀", 56.dp, Fg) { ctl.prev() }
            Glyph(if (ctl.playing) "❚❚" else "▶", 80.dp, Color.White, Red) { ctl.toggle() }
            Glyph("▶▶", 56.dp, Fg) { ctl.next() }
            Glyph(if (ctl.repeat == Player.REPEAT_MODE_ONE) "↻1" else "↻", 48.dp, if (ctl.repeat == Player.REPEAT_MODE_OFF) Dim else Red) { ctl.cycleRepeat() }
        }
        Spacer(Modifier.height(32.dp))
    }
}
