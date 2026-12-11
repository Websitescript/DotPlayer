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

fun toast(c: Context, m: String) = android.widget.Toast.makeText(c, m, android.widget.Toast.LENGTH_SHORT).show()

fun fmt(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }

@Composable
fun Modifier.bounceClick(onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed) 0.9f else 1f, spring(dampingRatio = 0.45f, stiffness = 500f), label = "bounce")
    return this.graphicsLayer { scaleX = sc; scaleY = sc }.clickable(interactionSource = src, indication = null, onClick = onClick)
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) Lime else Chip, tween(220), label = "pillbg")
    val fgc by animateColorAsState(if (selected) OnLime else Fg, tween(220), label = "pillfg")
    Text(
        text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = fgc, maxLines = 1,
        modifier = Modifier.bounceClick(onClick).clip(CircleShape).background(bg).padding(horizontal = 16.dp, vertical = 9.dp)
    )
}

@Composable
fun ActionPill(k: Ic, label: String, filled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.bounceClick(onClick).clip(CircleShape).background(if (filled) Lime else Chip).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Ico(k, 16.dp, if (filled) OnLime else Fg)
        Spacer(Modifier.width(6.dp))
        Text(label, color = if (filled) OnLime else Fg, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun IconBtn(k: Ic, box: Dp, tint: Color = Fg, fill: Color? = null, border: Boolean = false, icon: Dp = box * 0.45f, onClick: () -> Unit) {
    Box(
        Modifier.bounceClick(onClick).size(box).clip(CircleShape)
            .then(if (fill != null) Modifier.background(fill) else Modifier)
            .then(if (border) Modifier.border(1.dp, Faint, CircleShape) else Modifier),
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
            drawRoundRect(Lime, Offset(i * 2 * w, this.size.height - hh), Size(w, hh), CornerRadius(w / 2))
        }
    }
}

@Composable
fun EmptyHint(text: String) {
    Text(text, color = Dim, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(40.dp))
}

@Composable
fun SearchField(q: String, hint: String = "Search", onChange: (String) -> Unit) {
    BasicTextField(
        q, onChange, singleLine = true, cursorBrush = SolidColor(Lime),
        textStyle = TextStyle(color = Fg, fontSize = 15.sp),
        modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(CircleShape).background(Chip).padding(horizontal = 20.dp, vertical = 13.dp),
        decorationBox = { inner -> if (q.isEmpty()) Text(hint, color = Dim, fontSize = 15.sp); inner() }
    )
}

@Composable
fun ArtBox(uri: Uri?, modifier: Modifier, shape: Shape = RoundedCornerShape(0.dp), px: Int = 512) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, uri) {
        value = when {
            uri == null -> null
            uri.scheme == "ytthumb" -> withContext(Dispatchers.IO) { Yt.thumb(uri.schemeSpecificPart.toLongOrNull()) }
            Build.VERSION.SDK_INT < 29 -> null
            else -> withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.loadThumbnail(uri, android.util.Size(px, px), null).asImageBitmap() }.getOrNull()
            }
        }
    }
    Box(
        modifier.clip(shape).background(Brush.linearGradient(listOf(mix(Color(0xFF11140C), Lime, 0.06f), Color(0xFF11140C)))),
        contentAlignment = Alignment.Center
    ) {
        val b = bmp
        if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Ico(Ic.Note, 28.dp, Color(0x66FFFFFF))
    }
}

@Composable
fun Art(uri: Uri?, sz: Dp, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(14.dp)) =
    ArtBox(uri, modifier.size(sz), shape, (sz.value * 3).toInt().coerceIn(96, 720))

// ------------------------------------------------------------------ dialogs / sheets
@Composable
fun Sheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.clip(RoundedCornerShape(28.dp)).background(Color(0xFF191B16)).border(1.dp, Faint, RoundedCornerShape(28.dp)).padding(20.dp),
            content = content
        )
    }
}

@Composable
fun MenuRow(k: Ic, label: String, tint: Color = Fg, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Ico(k, 20.dp, tint)
        Spacer(Modifier.width(14.dp))
        Text(label, color = tint, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun NameDialog(title: String, initial: String, onOk: (String) -> Unit, onDismiss: () -> Unit, hint: String = "playlist name") {
    var t by remember { mutableStateOf(initial) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    Sheet(onDismiss) {
        Text(title, color = Fg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))
        BasicTextField(
            t, { t = it }, singleLine = true, cursorBrush = SolidColor(Lime),
            textStyle = TextStyle(color = Fg, fontSize = 16.sp),
            modifier = Modifier.fillMaxWidth().focusRequester(fr).clip(CircleShape).background(Chip).padding(horizontal = 18.dp, vertical = 12.dp),
            decorationBox = { inner -> if (t.isEmpty()) Text(hint, color = Dim, fontSize = 16.sp); inner() }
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
fun CheckDot(on: Boolean) {
    Box(
        Modifier.size(26.dp).clip(CircleShape).then(if (on) Modifier.background(Lime) else Modifier.border(1.dp, Faint, CircleShape)),
        contentAlignment = Alignment.Center
    ) { if (on) Ico(Ic.Check, 15.dp, OnLime) }
}

@Composable
fun AddToDialog(songId: Long, title: String, pls: Playlists, onDismiss: () -> Unit) {
    var newName by remember { mutableStateOf(false) }
    if (newName) {
        NameDialog("NEW PLAYLIST", "", { pls.create(it, songId); newName = false }, { newName = false })
    } else {
        Sheet(onDismiss) {
            Text("ADD TO PLAYLIST", color = Fg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(title, color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                pls.list.forEach { p ->
                    val inPl = songId in p.songs
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { pls.toggle(p, songId) }.padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(p.name, color = Fg, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        CheckDot(inPl)
                    }
                }
            }
            MenuRow(Ic.Plus, "NEW PLAYLIST", Lime) { newName = true }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { Pill("DONE", true, onDismiss) }
        }
    }
}

@Composable
fun SongMenu(s: Song, ctl: Ctl, favs: Favs, onPlaylist: () -> Unit, onArtist: (String) -> Unit = {}, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val fav = favs.has(s.id)
    Sheet(onDismiss) {
        Text(s.title, color = Fg, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(s.artist, color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
        MenuRow(Ic.Next, "PLAY NEXT") { ctl.playNext(listOf(s)); toast(ctx, "Playing next"); onDismiss() }
        MenuRow(Ic.Queue, "ADD TO QUEUE") { ctl.addToQueue(listOf(s)); toast(ctx, "Added to queue"); onDismiss() }
        MenuRow(Ic.PlaylistAdd, "ADD TO PLAYLIST") { onDismiss(); onPlaylist() }
        MenuRow(if (fav) Ic.HeartFill else Ic.Heart, if (fav) "REMOVE FROM FAVORITES" else "ADD TO FAVORITES", if (fav) Heart else Fg) { favs.toggle(s.id); onDismiss() }
        if (s.id < 0) {
            val ver = Yt.version
            Yt.splitArtists(s.artist).take(2).forEach { a ->
                val saved = remember(ver, a) { Yt.isArtistSaved(a) }
                MenuRow(Ic.Arrow, "OPEN ARTIST: ${a.uppercase()}") { onDismiss(); onArtist(a) }
                MenuRow(if (saved) Ic.Close else Ic.Plus, (if (saved) "REMOVE ARTIST: " else "SAVE ARTIST: ") + a.uppercase(), if (saved) Danger else Fg) {
                    if (saved) Yt.removeArtist(a) else Yt.saveArtist(a, s.id)
                    toast(ctx, if (saved) "Artist removed" else "Artist saved"); onDismiss()
                }
            }
        }
    }
}

@Composable
fun SleepSheet(onDismiss: () -> Unit) {
    Sheet(onDismiss) {
        Text("SLEEP TIMER", color = Fg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text("Pauses the music automatically", color = Dim, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
        listOf(15, 30, 45, 60).forEach { m -> MenuRow(Ic.Timer, "$m MIN") { SleepTimer.set(m); onDismiss() } }
        MenuRow(Ic.Timer, "END OF SONG") { SleepTimer.setEnd(); onDismiss() }
        if (SleepTimer.active) MenuRow(Ic.Close, "TURN OFF", Danger) { SleepTimer.clear(); onDismiss() }
    }
}

// ------------------------------------------------------------------ rows / lists
@Composable
fun SongRow(s: Song, cur: Boolean, playing: Boolean, onClick: () -> Unit, onMore: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 20.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Art(s.uri, 50.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(s.title, color = if (cur) Lime else Fg, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.artist, color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        if (cur) Eq(playing) else Text(fmt(s.durationMs), color = Dim, fontSize = 12.sp)
        IconBtn(Ic.More, 40.dp, Dim, icon = 18.dp, onClick = onMore)
    }
}

@Composable
fun SongList(list: List<Song>, ctl: Ctl, onOpen: () -> Unit, onMore: (Song) -> Unit, modifier: Modifier) {
    val cur = ctl.item?.mediaId
    LazyColumn(modifier) {
        items(list.size) { i ->
            val s = list[i]
            SongRow(s, s.id.toString() == cur, ctl.playing, { ctl.play(list, i); onOpen() }, { onMore(s) })
        }
    }
}

@Composable
fun EditRow(s: Song, i: Int, n: Int, onUp: () -> Unit, onDown: () -> Unit, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Ico(Ic.Reorder, 18.dp, Dim)
        Spacer(Modifier.width(12.dp))
        Art(s.uri, 42.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.title, color = Fg, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.artist, color = Dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconBtn(Ic.Up, 38.dp, if (i > 0) Fg else Faint, border = true, icon = 18.dp) { if (i > 0) onUp() }
        Spacer(Modifier.width(6.dp))
        IconBtn(Ic.Down, 38.dp, if (i < n - 1) Fg else Faint, border = true, icon = 18.dp) { if (i < n - 1) onDown() }
        Spacer(Modifier.width(6.dp))
        IconBtn(Ic.Close, 38.dp, Danger, border = true, icon = 16.dp, onClick = onRemove)
    }
}

@Composable
fun Mini(ctl: Ctl, onOpen: () -> Unit) {
    val m = ctl.item ?: return
    val frac = if (ctl.dur > 0) (ctl.pos.toFloat() / ctl.dur).coerceIn(0f, 1f) else 0f
    val prog by animateFloatAsState(frac, tween(250), label = "miniprog")
    Column(
        Modifier.bounceClick(onOpen).fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).clip(RoundedCornerShape(26.dp))
            .background(Color(0xFF1C1F17)).padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Art(m.mediaId.toLongOrNull()?.let(::songUri), 46.dp, shape = CircleShape)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(m.mediaMetadata.title?.toString() ?: "", color = Fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(m.mediaMetadata.artist?.toString() ?: "", color = Dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconBtn(Ic.Prev, 40.dp, Fg, icon = 20.dp) { ctl.prev() }
            IconBtn(if (ctl.playing) Ic.Pause else Ic.Play, 44.dp, OnLime, Lime, icon = 22.dp) { ctl.toggle() }
            IconBtn(Ic.Next, 40.dp, Fg, icon = 20.dp) { ctl.next() }
            IconBtn(Ic.Close, 34.dp, Dim, icon = 16.dp) { ctl.closeSong() }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().padding(horizontal = 6.dp).height(3.dp).clip(CircleShape).background(Faint)) {
            Box(Modifier.fillMaxWidth(prog).fillMaxHeight().background(Lime))
        }
    }
}

private val navLabels = listOf("Home", "Library", "Search", "Favorites", "Settings")
private val navIcons = listOf(Ic.Home, Ic.Library, Ic.Search, Ic.Heart, Ic.Gear)

@Composable
fun NavBar(sel: Int, onSel: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(36.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF181B13), mix(Color(0xFF181B13), Lime, 0.04f), Color(0xFF181B13))))
            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(36.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
    ) {
        navIcons.forEachIndexed { i, ic ->
            val on = i == sel
            val bg by animateColorAsState(if (on) Lime else Color.Transparent, tween(260), label = "navbg")
            val tint by animateColorAsState(if (on) OnLime else Color(0xCCFFFFFF), tween(260), label = "navtint")
            Row(
                Modifier.bounceClick { onSel(i) }.clip(CircleShape).background(bg)
                    .animateContentSize(spring(dampingRatio = 0.8f, stiffness = 300f))
                    .padding(horizontal = if (on) 16.dp else 13.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Ico(ic, 24.dp, tint, filled = on)
                AnimatedVisibility(on, enter = fadeIn(tween(220)) + expandHorizontally(), exit = fadeOut(tween(100)) + shrinkHorizontally()) {
                    Text(navLabels[i], color = OnLime, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}
