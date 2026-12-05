package com.falah.dotplayer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    private var ctl: Ctl? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val c = Ctl(applicationContext)
        ctl = c
        val pls = Playlists(applicationContext)
        setContent { App(c, pls) }
    }
    override fun onDestroy() { ctl?.release(); super.onDestroy() }
}

private fun audioPerm() = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
private fun hasPerm(c: Context) = ContextCompat.checkSelfPermission(c, audioPerm()) == PackageManager.PERMISSION_GRANTED
fun fmt(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }

// ------------------------------------------------------------------ app root
@Composable
fun App(ctl: Ctl, pls: Playlists) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(hasPerm(ctx)) }
    var songs by remember { mutableStateOf(emptyList<Song>()) }
    var open by remember { mutableStateOf(false) }
    var addTo by remember { mutableStateOf<Long?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted = hasPerm(ctx) }
    val speed = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        if (!granted || Build.VERSION.SDK_INT >= 33) {
            val p = mutableListOf(audioPerm())
            if (Build.VERSION.SDK_INT >= 33) p.add(Manifest.permission.POST_NOTIFICATIONS)
            launcher.launch(p.toTypedArray())
        }
    }
    LaunchedEffect(granted) {
        if (granted) {
            songs = withContext(Dispatchers.IO) { loadSongs(ctx) }
            if (songs.isNotEmpty()) pls.prune(songs.map { it.id }.toSet())
        }
    }
    LaunchedEffect(ctl.playing) { while (ctl.playing) { ctl.tick(); delay(250) } }
    // disc spin: eases up to speed on play and winds down on pause
    LaunchedEffect(ctl.playing) {
        coroutineScope {
            launch { speed.animateTo(if (ctl.playing) 1f else 0f, tween(1000)) }
            var last = 0L
            while (speed.value > 0.001f || ctl.playing) {
                withFrameNanos { t ->
                    if (last != 0L) ctl.angle = (ctl.angle + (t - last) / 1e9f * 70f * speed.value) % 360f
                    last = t
                }
            }
        }
    }
    BackHandler(open) { open = false }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (!granted) {
            Column(Modifier.fillMaxSize().statusBarsPadding().padding(32.dp), verticalArrangement = Arrangement.Center) {
                AppHeader()
                Spacer(Modifier.height(16.dp))
                Text("Allow access to audio files to see your library.", color = Dim, fontFamily = Mono, fontSize = 14.sp)
                Spacer(Modifier.height(24.dp))
                Pill("GRANT ACCESS", true) { launcher.launch(arrayOf(audioPerm())) }
            }
        } else {
            Library(songs, ctl, pls, { open = true }, { addTo = it })
        }
        AnimatedVisibility(open, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            NowPlaying(ctl, { open = false }) { ctl.item?.mediaId?.toLongOrNull()?.let { addTo = it } }
        }
        addTo?.let { id -> AddToDialog(id, songs.firstOrNull { it.id == id }?.title ?: "", pls) { addTo = null } }
    }
}

// ------------------------------------------------------------------ small pieces
private val NOTE = listOf("...#######.", "...#######.", "...#.....#.", "...#.....#.", "...#.....#.", "...#.....#.", ".###...###.", "####..####.", ".###...###.")

@Composable
fun DotNote(sz: Dp) {
    Canvas(Modifier.size(sz)) {
        val cell = this.size.width / 11f
        val oy = (this.size.height - cell * NOTE.size) / 2f
        NOTE.forEachIndexed { r, row ->
            row.forEachIndexed { c, ch ->
                if (ch == '#') drawCircle(if (r >= 6) Red else Fg, cell * 0.38f, Offset(cell * (c + 0.5f), oy + cell * (r + 0.5f)))
            }
        }
    }
}

@Composable
fun AppHeader() {
    Row(Modifier.padding(start = 24.dp, top = 16.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(Card).border(1.dp, Faint, RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) { DotNote(32.dp) }
        Spacer(Modifier.width(14.dp))
        Text(
            buildAnnotatedString { append("dot player"); withStyle(SpanStyle(color = Red)) { append(".") } },
            color = Fg, fontFamily = Mono, fontSize = 28.sp, fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text, fontFamily = Mono, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        color = if (selected) Color.Black else Fg,
        modifier = Modifier.clip(CircleShape)
            .then(if (selected) Modifier.background(Fg) else Modifier.border(1.dp, Faint, CircleShape))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)
    )
}

@Composable
fun ActionPill(k: Ic, label: String, filled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(CircleShape)
            .then(if (filled) Modifier.background(Fg) else Modifier.border(1.dp, Faint, CircleShape))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Ico(k, 16.dp, if (filled) Color.Black else Fg)
        Spacer(Modifier.width(6.dp))
        Text(label, color = if (filled) Color.Black else Fg, fontFamily = Mono, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun IconBtn(k: Ic, box: Dp, tint: Color = Fg, fill: Color? = null, border: Boolean = false, icon: Dp = box * 0.45f, onClick: () -> Unit) {
    Box(
        Modifier.size(box).clip(CircleShape)
            .then(if (fill != null) Modifier.background(fill) else Modifier)
            .then(if (border) Modifier.border(1.dp, Faint, CircleShape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Ico(k, icon, tint) }
}

@Composable
fun Eq(active: Boolean) {
    val t = rememberInfiniteTransition(label = "eq")
    val a by t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse), label = "a")
    val b by t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(610, easing = LinearEasing), RepeatMode.Reverse), label = "b")
    val c by t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(510, easing = LinearEasing), RepeatMode.Reverse), label = "c")
    Canvas(Modifier.size(20.dp, 16.dp)) {
        val w = this.size.width / 5f
        listOf(a, b, c).forEachIndexed { i, h ->
            val hh = this.size.height * (if (active) h else 0.3f)
            drawRoundRect(Red, Offset(i * 2 * w, this.size.height - hh), Size(w, hh), CornerRadius(w / 2))
        }
    }
}

@Composable
fun EmptyHint(text: String) {
    Text(text, color = Dim, fontFamily = Mono, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(40.dp))
}

@Composable
fun SearchField(q: String, onChange: (String) -> Unit) {
    BasicTextField(
        q, onChange, singleLine = true, cursorBrush = SolidColor(Red),
        textStyle = TextStyle(color = Fg, fontFamily = Mono, fontSize = 14.sp),
        modifier = Modifier.padding(horizontal = 24.dp).fillMaxWidth().clip(CircleShape).background(Card).border(1.dp, Faint, CircleShape).padding(horizontal = 18.dp, vertical = 12.dp),
        decorationBox = { inner -> if (q.isEmpty()) Text("search", color = Dim, fontFamily = Mono, fontSize = 14.sp); inner() }
    )
}

@Composable
fun Art(uri: Uri?, sz: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, uri) {
        value = if (uri == null || Build.VERSION.SDK_INT < 29) null else withContext(Dispatchers.IO) {
            runCatching {
                val px = (sz.value * 3).toInt().coerceIn(96, 720)
                ctx.contentResolver.loadThumbnail(uri, android.util.Size(px, px), null).asImageBitmap()
            }.getOrNull()
        }
    }
    Box(modifier.size(sz).clip(CircleShape).background(Card), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Canvas(Modifier.fillMaxSize(0.5f)) {
            val step = this.size.width / 4
            for (x in 0..4) for (y in 0..4) drawCircle(Faint, step * 0.14f, Offset(x * step, y * step))
        }
    }
}

// ------------------------------------------------------------------ dialogs
@Composable
fun Sheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.clip(RoundedCornerShape(28.dp)).background(Color(0xFF141414)).border(1.dp, Faint, RoundedCornerShape(28.dp)).padding(20.dp),
            content = content
        )
    }
}

@Composable
fun NameDialog(title: String, initial: String, onOk: (String) -> Unit, onDismiss: () -> Unit) {
    var t by remember { mutableStateOf(initial) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    Sheet(onDismiss) {
        Text(title, color = Fg, fontFamily = Mono, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))
        BasicTextField(
            t, { t = it }, singleLine = true, cursorBrush = SolidColor(Red),
            textStyle = TextStyle(color = Fg, fontFamily = Mono, fontSize = 15.sp),
            modifier = Modifier.fillMaxWidth().focusRequester(fr).clip(CircleShape).background(Card).border(1.dp, Faint, CircleShape).padding(horizontal = 18.dp, vertical = 12.dp),
            decorationBox = { inner -> if (t.isEmpty()) Text("playlist name", color = Dim, fontFamily = Mono, fontSize = 15.sp); inner() }
        )
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Pill("CANCEL", false, onDismiss)
            Spacer(Modifier.width(8.dp))
            Pill("SAVE", true) { if (t.isNotBlank()) onOk(t.trim()) }
        }
    }
}

@Composable
fun AddToDialog(songId: Long, title: String, pls: Playlists, onDismiss: () -> Unit) {
    var newName by remember { mutableStateOf(false) }
    if (newName) {
        NameDialog("NEW PLAYLIST", "", { pls.create(it, songId); newName = false }, { newName = false })
    } else {
        Sheet(onDismiss) {
            Text("ADD TO PLAYLIST", color = Fg, fontFamily = Mono, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(title, color = Dim, fontFamily = Mono, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                pls.list.forEach { p ->
                    val inPl = songId in p.songs
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { pls.toggle(p, songId) }.padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(p.name, color = Fg, fontFamily = Mono, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        CheckDot(inPl)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { newName = true }.padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Ico(Ic.Plus, 18.dp, Red)
                Spacer(Modifier.width(10.dp))
                Text("NEW PLAYLIST", color = Red, fontFamily = Mono, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { Pill("DONE", true, onDismiss) }
        }
    }
}

@Composable
fun CheckDot(on: Boolean) {
    Box(
        Modifier.size(26.dp).clip(CircleShape).then(if (on) Modifier.background(Red) else Modifier.border(1.dp, Faint, CircleShape)),
        contentAlignment = Alignment.Center
    ) { if (on) Ico(Ic.Check, 15.dp, Color.White) }
}

// ------------------------------------------------------------------ library
@Composable
fun SongRow(s: Song, cur: Boolean, playing: Boolean, onClick: () -> Unit, onMore: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 24.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Art(s.uri, 48.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(s.title, color = if (cur) Red else Fg, fontFamily = Mono, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.artist, color = Dim, fontFamily = Mono, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        if (cur) Eq(playing) else Text(fmt(s.durationMs), color = Dim, fontFamily = Mono, fontSize = 12.sp)
        IconBtn(Ic.More, 40.dp, Dim, icon = 18.dp, onClick = onMore)
    }
}

@Composable
fun SongList(list: List<Song>, ctl: Ctl, onOpen: () -> Unit, onAdd: (Long) -> Unit, modifier: Modifier) {
    val cur = ctl.item?.mediaId
    LazyColumn(modifier) {
        items(list.size) { i ->
            val s = list[i]
            SongRow(s, s.id.toString() == cur, ctl.playing, { ctl.play(list, i); onOpen() }, { onAdd(s.id) })
        }
    }
}

@Composable
fun EditRow(s: Song, i: Int, n: Int, onUp: () -> Unit, onDown: () -> Unit, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Ico(Ic.Reorder, 18.dp, Dim)
        Spacer(Modifier.width(12.dp))
        Art(s.uri, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.title, color = Fg, fontFamily = Mono, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.artist, color = Dim, fontFamily = Mono, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconBtn(Ic.Up, 38.dp, if (i > 0) Fg else Faint, border = true, icon = 18.dp) { if (i > 0) onUp() }
        Spacer(Modifier.width(6.dp))
        IconBtn(Ic.Down, 38.dp, if (i < n - 1) Fg else Faint, border = true, icon = 18.dp) { if (i < n - 1) onDown() }
        Spacer(Modifier.width(6.dp))
        IconBtn(Ic.Close, 38.dp, Red, border = true, icon = 16.dp, onClick = onRemove)
    }
}

@Composable
fun Mini(ctl: Ctl, onOpen: () -> Unit) {
    val m = ctl.item ?: return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(40.dp)).background(Card)
            .border(1.dp, Faint, RoundedCornerShape(40.dp)).clickable(onClick = onOpen).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Art(m.mediaId.toLongOrNull()?.let(::songUri), 48.dp, Modifier.graphicsLayer { rotationZ = ctl.angle })
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(m.mediaMetadata.title?.toString() ?: "", color = Fg, fontFamily = Mono, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(m.mediaMetadata.artist?.toString() ?: "", color = Dim, fontFamily = Mono, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconBtn(Ic.Prev, 40.dp, Fg, icon = 20.dp) { ctl.prev() }
        IconBtn(if (ctl.playing) Ic.Pause else Ic.Play, 46.dp, Color.White, Red, icon = 22.dp) { ctl.toggle() }
        IconBtn(Ic.Next, 40.dp, Fg, icon = 20.dp) { ctl.next() }
    }
}

@Composable
fun Library(songs: List<Song>, ctl: Ctl, pls: Playlists, onOpen: () -> Unit, onAdd: (Long) -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var group by remember { mutableStateOf<String?>(null) }
    var openPl by remember { mutableStateOf<Long?>(null) }
    var picker by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf(false) }
    var newDialog by remember { mutableStateOf(false) }
    var renameDialog by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    val byId = remember(songs) { songs.associateBy { it.id } }
    val curId = ctl.item?.mediaId
    val pl = openPl?.let { id -> pls.list.firstOrNull { it.id == id } }

    BackHandler(picker) { picker = false }
    BackHandler(!picker && pl != null) { openPl = null; edit = false }
    BackHandler(!picker && pl == null && group != null) { group = null }

    val groups = remember(songs, tab) {
        if (tab == 1 || tab == 2) songs.groupBy { if (tab == 1) it.album else it.artist }.toList().sortedBy { it.first.lowercase() }
        else emptyList<Pair<String, List<Song>>>()
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            AppHeader()
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("SONGS", "ALBUMS", "ARTISTS", "PLAYLISTS").forEachIndexed { i, t ->
                    Pill(t, tab == i) { tab = i; group = null; openPl = null; edit = false }
                }
            }
            Spacer(Modifier.height(12.dp))

            when {
                tab == 0 -> {
                    val shown = songs.filter { q.isBlank() || it.title.contains(q, true) || it.artist.contains(q, true) }
                    SearchField(q) { q = it }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                        ActionPill(Ic.Play, "PLAY ALL", true) { if (shown.isNotEmpty()) { ctl.play(shown, 0, false); onOpen() } }
                        Spacer(Modifier.width(8.dp))
                        ActionPill(Ic.Shuffle, "SHUFFLE", false) { if (shown.isNotEmpty()) { ctl.play(shown, shown.indices.random(), true); onOpen() } }
                        Spacer(Modifier.weight(1f))
                        Text("${shown.size} TRACKS", color = Dim, fontFamily = Mono, fontSize = 11.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    SongList(shown, ctl, onOpen, onAdd, Modifier.weight(1f))
                }

                tab == 3 && pl == null -> {
                    Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${pls.list.size} PLAYLISTS", color = Dim, fontFamily = Mono, fontSize = 11.sp)
                        Spacer(Modifier.weight(1f))
                        if (pls.list.isNotEmpty()) {
                            ActionPill(Ic.Reorder, if (edit) "DONE" else "EDIT", edit) { edit = !edit }
                            Spacer(Modifier.width(8.dp))
                        }
                        ActionPill(Ic.Plus, "NEW", true) { newDialog = true }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (pls.list.isEmpty()) EmptyHint("No playlists yet.\nTap NEW to create your first one.")
                    else LazyColumn(Modifier.weight(1f)) {
                        itemsIndexed(pls.list, key = { _, p -> p.id }) { i, p ->
                            Row(
                                Modifier.fillMaxWidth().clickable { if (!edit) openPl = p.id }.padding(start = 24.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Art(p.songs.firstOrNull()?.let(::songUri), 52.dp)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(p.name, color = Fg, fontFamily = Mono, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${p.songs.size} tracks", color = Dim, fontFamily = Mono, fontSize = 12.sp)
                                }
                                if (edit) {
                                    IconBtn(Ic.Up, 38.dp, if (i > 0) Fg else Faint, border = true, icon = 18.dp) { pls.moveList(i, -1) }
                                    Spacer(Modifier.width(6.dp))
                                    IconBtn(Ic.Down, 38.dp, if (i < pls.list.size - 1) Fg else Faint, border = true, icon = 18.dp) { pls.moveList(i, 1) }
                                    Spacer(Modifier.width(6.dp))
                                    IconBtn(Ic.Trash, 38.dp, Red, border = true, icon = 18.dp) { pls.delete(p) }
                                }
                            }
                        }
                    }
                }

                tab == 3 && pl != null -> {
                    val list = pl.songs.mapNotNull { byId[it] }
                    Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBtn(Ic.Back, 44.dp, border = true) { openPl = null; edit = false }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f).clickable { renameDialog = true }) {
                            Text(pl.name, color = Fg, fontFamily = Mono, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${list.size} tracks", color = Dim, fontFamily = Mono, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionPill(Ic.Play, "PLAY", true) { if (list.isNotEmpty()) { ctl.play(list, 0, false); onOpen() } }
                        ActionPill(Ic.Shuffle, "SHUFFLE", false) { if (list.isNotEmpty()) { ctl.play(list, list.indices.random(), true); onOpen() } }
                        ActionPill(Ic.Plus, "ADD", false) { picker = true }
                        ActionPill(Ic.Reorder, if (edit) "DONE" else "EDIT", edit) { edit = !edit }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (list.isEmpty()) EmptyHint("Nothing here yet.\nTap ADD to pick songs.")
                    else LazyColumn(Modifier.weight(1f)) {
                        itemsIndexed(list, key = { _, s -> s.id }) { i, s ->
                            if (edit) EditRow(s, i, list.size, { pls.moveSong(pl, s.id, -1) }, { pls.moveSong(pl, s.id, 1) }, { pls.removeSong(pl, s.id) })
                            else SongRow(s, s.id.toString() == curId, ctl.playing, { ctl.play(list, i); onOpen() }, { onAdd(s.id) })
                        }
                    }
                }

                group == null -> {
                    LazyColumn(Modifier.weight(1f)) {
                        items(groups.size) { gi ->
                            val (name, list) = groups[gi]
                            Row(Modifier.fillMaxWidth().clickable { group = name }.padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Art(list.first().uri, 52.dp)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(name, color = Fg, fontFamily = Mono, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${list.size} tracks", color = Dim, fontFamily = Mono, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                else -> {
                    val list = songs.filter { (if (tab == 1) it.album else it.artist) == group }
                    Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBtn(Ic.Back, 44.dp, border = true) { group = null }
                        Spacer(Modifier.width(12.dp))
                        Text(group ?: "", color = Fg, fontFamily = Mono, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(8.dp))
                    SongList(list, ctl, onOpen, onAdd, Modifier.weight(1f))
                }
            }

            Mini(ctl, onOpen)
            Spacer(Modifier.navigationBarsPadding())
        }
        if (picker && pl != null) SongPicker(pl, songs, pls) { picker = false }
    }
    if (newDialog) NameDialog("NEW PLAYLIST", "", { pls.create(it); newDialog = false }, { newDialog = false })
    if (renameDialog && pl != null) NameDialog("RENAME PLAYLIST", pl.name, { pls.rename(pl, it); renameDialog = false }, { renameDialog = false })
}

@Composable
fun SongPicker(pl: Playlist, songs: List<Song>, pls: Playlists, onDone: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val shown = songs.filter { q.isBlank() || it.title.contains(q, true) || it.artist.contains(q, true) }
    Column(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { } }.statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("ADD SONGS", color = Dim, fontFamily = Mono, fontSize = 11.sp)
                Text(pl.name, color = Fg, fontFamily = Mono, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Pill("DONE", true, onDone)
        }
        SearchField(q) { q = it }
        Spacer(Modifier.height(6.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(shown.size) { i ->
                val s = shown[i]
                Row(Modifier.fillMaxWidth().clickable { pls.toggle(pl, s.id) }.padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Art(s.uri, 44.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.title, color = Fg, fontFamily = Mono, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.artist, color = Dim, fontFamily = Mono, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    CheckDot(s.id in pl.songs)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ now playing
@Composable
fun DotBar(pos: Long, dur: Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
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
        val n = 44
        val step = this.size.width / n
        val head = (frac * (n - 1)).toInt()
        for (i in 0 until n) {
            val r = if (i == head) 5.dp.toPx() else 3.dp.toPx()
            drawCircle(if (i == head) Red else if (i < head) Fg else Faint, r, Offset(step * (i + 0.5f), this.size.height / 2))
        }
    }
}

@Composable
fun Disc(uri: Uri?, ctl: Ctl, outer: Dp) {
    val d = outer - 56.dp
    Box(Modifier.size(outer), contentAlignment = Alignment.Center) {
        // slow counter-rotating dotted ring
        Canvas(Modifier.fillMaxSize().graphicsLayer { rotationZ = -ctl.angle * 0.3f }) {
            val n = 72
            val rad = this.size.minDimension / 2 - 8.dp.toPx()
            for (i in 0 until n) {
                val a = i * 2 * PI / n
                val big = i % 6 == 0
                drawCircle(if (big) Red else Faint, (if (big) 3.5f else 2.2f).dp.toPx(), center + Offset((cos(a) * rad).toFloat(), (sin(a) * rad).toFloat()))
            }
        }
        // the disc itself spins
        Art(uri, d, Modifier.graphicsLayer { rotationZ = ctl.angle })
        // fixed overlay: grooves, light reflection, centre hole
        Canvas(Modifier.size(d)) {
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
fun NowPlaying(ctl: Ctl, onClose: () -> Unit, onAdd: () -> Unit) {
    val m = ctl.item
    Column(
        Modifier.fillMaxSize().background(Color.Black)
            .pointerInput(Unit) { detectTapGestures { } } // swallow taps so nothing behind this screen gets them
            .statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Ic.Down, 46.dp, border = true, icon = 22.dp, onClick = onClose)
            Spacer(Modifier.weight(1f))
            Text("NOW PLAYING", color = Dim, fontFamily = Mono, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            IconBtn(Ic.PlaylistAdd, 46.dp, border = true, icon = 22.dp, onClick = onAdd)
        }
        Spacer(Modifier.weight(1f))
        Disc(m?.mediaId?.toLongOrNull()?.let(::songUri), ctl, 320.dp)
        Spacer(Modifier.weight(1f))
        Text(m?.mediaMetadata?.title?.toString() ?: "", color = Fg, fontFamily = Mono, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
        Text(m?.mediaMetadata?.artist?.toString() ?: "", color = Dim, fontFamily = Mono, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
        Spacer(Modifier.height(16.dp))
        DotBar(ctl.pos, ctl.dur, { ctl.seek(it) })
        Row(Modifier.fillMaxWidth()) {
            Text(fmt(ctl.pos), color = Dim, fontFamily = Mono, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Text(fmt(ctl.dur), color = Dim, fontFamily = Mono, fontSize = 12.sp)
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Ic.Shuffle, 48.dp, if (ctl.shuffle) Red else Dim, icon = 24.dp) { ctl.toggleShuffle() }
            IconBtn(Ic.Prev, 56.dp, Fg, icon = 28.dp) { ctl.prev() }
            IconBtn(if (ctl.playing) Ic.Pause else Ic.Play, 80.dp, Color.White, Red, icon = 36.dp) { ctl.toggle() }
            IconBtn(Ic.Next, 56.dp, Fg, icon = 28.dp) { ctl.next() }
            IconBtn(if (ctl.repeat == Player.REPEAT_MODE_ONE) Ic.RepeatOne else Ic.Repeat, 48.dp, if (ctl.repeat == Player.REPEAT_MODE_OFF) Dim else Red, icon = 24.dp) { ctl.cycleRepeat() }
        }
        Spacer(Modifier.height(32.dp))
    }
}
