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
fun LibraryScreen(
    songs: List<Song>, ctl: Ctl, pls: Playlists, request: LibReq?, onHandled: () -> Unit,
    blocked: Boolean, onOpen: () -> Unit, onMore: (Song) -> Unit,
    yt: Boolean = false, onYtArtist: (String) -> Unit = {}
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var group by remember { mutableStateOf<String?>(null) }
    var openPl by remember { mutableStateOf<Long?>(null) }
    var picker by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf(false) }
    var newDialog by remember { mutableStateOf(false) }
    var impDlg by remember { mutableStateOf(false) }
    var artDlg by remember { mutableStateOf(false) }
    var renameDialog by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }

    LaunchedEffect(request) {
        val r = request
        if (r != null) { tab = r.tab; group = r.name; openPl = r.plId; edit = false; onHandled() }
    }

    val byId = remember(songs) { songs.associateBy { it.id } }
    val curId = ctl.item?.mediaId
    val pl = openPl?.let { id -> pls.list.firstOrNull { it.id == id } }

    BackHandler(!blocked && picker) { picker = false }
    BackHandler(!blocked && !picker && pl != null) { openPl = null; edit = false }
    BackHandler(!blocked && !picker && pl == null && group != null) { group = null }

    val groups = remember(songs, tab) {
        if (tab == 1 || tab == 2) songs.groupBy { if (tab == 1) it.album else it.artist }.toList().sortedBy { it.first.lowercase() }
        else emptyList<Pair<String, List<Song>>>()
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Text("Library", color = Fg, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 12.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Songs", "Albums", "Artists", "Playlists").forEachIndexed { i, t ->
                    Pill(t, tab == i) { tab = i; group = null; openPl = null; edit = false }
                }
            }
            Spacer(Modifier.height(12.dp))

            when {
                tab == 0 -> {
                    val shown = songs.filter { q.isBlank() || it.title.contains(q, true) || it.artist.contains(q, true) }
                    SearchField(q, "Filter songs") { q = it }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        ActionPill(Ic.Play, "PLAY ALL", true) { if (shown.isNotEmpty()) { ctl.play(shown, 0, false); onOpen() } }
                        Spacer(Modifier.width(8.dp))
                        ActionPill(Ic.Shuffle, "SHUFFLE", false) { if (shown.isNotEmpty()) { ctl.play(shown, shown.indices.random(), true); onOpen() } }
                        Spacer(Modifier.weight(1f))
                        Text("${shown.size} TRACKS", color = Dim, fontSize = 11.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    SongList(shown, ctl, onOpen, onMore, Modifier.weight(1f))
                }

                tab == 3 && pl == null -> {
                    Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${pls.list.size} PLAYLISTS", color = Dim, fontSize = 11.sp)
                        Spacer(Modifier.weight(1f))
                        if (pls.list.isNotEmpty()) {
                            ActionPill(Ic.Reorder, if (edit) "DONE" else "EDIT", edit) { edit = !edit }
                            Spacer(Modifier.width(8.dp))
                        }
                        if (yt) { ActionPill(Ic.Queue, "LINK", false) { impDlg = true }; Spacer(Modifier.width(8.dp)) }
                        ActionPill(Ic.Plus, "NEW", true) { newDialog = true }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (pls.list.isEmpty()) EmptyHint("No playlists yet.\nTap NEW to create your first one.")
                    else LazyColumn(Modifier.weight(1f)) {
                        itemsIndexed(pls.list, key = { _, p -> p.id }) { i, p ->
                            Row(
                                Modifier.fillMaxWidth().clickable { if (!edit) openPl = p.id }.padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Art(p.songs.firstOrNull()?.let(::songUri), 54.dp)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(p.name, color = Fg, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${p.songs.size} tracks", color = Dim, fontSize = 12.sp)
                                }
                                if (edit) {
                                    IconBtn(Ic.Up, 38.dp, if (i > 0) Fg else Faint, border = true, icon = 18.dp) { pls.moveList(i, -1) }
                                    Spacer(Modifier.width(6.dp))
                                    IconBtn(Ic.Down, 38.dp, if (i < pls.list.size - 1) Fg else Faint, border = true, icon = 18.dp) { pls.moveList(i, 1) }
                                    Spacer(Modifier.width(6.dp))
                                    IconBtn(Ic.Trash, 38.dp, Danger, border = true, icon = 18.dp) { pls.delete(p) }
                                }
                            }
                        }
                    }
                }

                tab == 3 && pl != null -> {
                    val list = pl.songs.mapNotNull { byId[it] }
                    Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBtn(Ic.Back, 44.dp, border = true) { openPl = null; edit = false }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f).clickable { renameDialog = true }) {
                            Text(pl.name, color = Fg, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${list.size} tracks", color = Dim, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionPill(Ic.Play, "PLAY", true) { if (list.isNotEmpty()) { ctl.play(list, 0, false); onOpen() } }
                        ActionPill(Ic.Shuffle, "SHUFFLE", false) { if (list.isNotEmpty()) { ctl.play(list, list.indices.random(), true); onOpen() } }
                        ActionPill(Ic.Plus, "ADD", false) { picker = true }
                        ActionPill(Ic.Next, "PLAY NEXT", false) { if (list.isNotEmpty()) { ctl.playNext(list); toast(ctx, "Playlist plays next") } }
                        ActionPill(Ic.Queue, "ADD TO QUEUE", false) { if (list.isNotEmpty()) { ctl.addToQueue(list); toast(ctx, "Added to queue") } }
                        ActionPill(Ic.Reorder, if (edit) "DONE" else "EDIT", edit) { edit = !edit }
                        val src = Yt.source(pl.id)
                        if (src != null) ActionPill(Ic.Next, "REFRESH FROM YOUTUBE", false) {
                            toast(ctx, "Checking playlist…")
                            scope.launch {
                                try {
                                    val r = Yt.importPlaylist(src)
                                    Yt.adopt(r.tracks)
                                    val n = pls.addMissing(pl, r.tracks.map { it.id })
                                    toast(ctx, if (n == 0) "Already up to date" else "Added $n new songs")
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    toast(ctx, "Couldn't refresh. Is the playlist still public?")
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (list.isEmpty()) EmptyHint("Nothing here yet.\nTap ADD to pick songs.")
                    else LazyColumn(Modifier.weight(1f)) {
                        itemsIndexed(list, key = { _, s -> s.id }) { i, s ->
                            if (edit) EditRow(s, i, list.size, { pls.moveSong(pl, s.id, -1) }, { pls.moveSong(pl, s.id, 1) }, { pls.removeSong(pl, s.id) })
                            else SongRow(s, s.id.toString() == curId, ctl.playing, { ctl.play(list, i); onOpen() }, { onMore(s) })
                        }
                    }
                }

                yt && tab == 2 -> {
                    val saved = remember(Yt.version) { Yt.savedArtists() }
                    Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${saved.size} SAVED ARTISTS", color = Dim, fontSize = 11.sp)
                        Spacer(Modifier.weight(1f))
                        ActionPill(Ic.Plus, "ADD LINK", true) { artDlg = true }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (saved.isEmpty()) EmptyHint("No saved artists yet.\nTap ADD LINK, or save one from a song's menu.")
                    else LazyColumn(Modifier.weight(1f)) {
                        items(saved.size) { i ->
                            val (name, sid) = saved[i]
                            Row(Modifier.fillMaxWidth().clickable { onYtArtist(name) }.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Art(songUri(sid), 54.dp, shape = CircleShape)
                                Spacer(Modifier.width(14.dp))
                                Text(name, color = Fg, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                group == null -> {
                    LazyColumn(Modifier.weight(1f)) {
                        items(groups.size) { gi ->
                            val (name, list) = groups[gi]
                            Row(
                                Modifier.fillMaxWidth().clickable { group = name }.padding(horizontal = 20.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Art(list.first().uri, 54.dp)
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(name, color = Fg, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${list.size} tracks", color = Dim, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                else -> {
                    val list = songs.filter { (if (tab == 1) it.album else it.artist) == group }
                    Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconBtn(Ic.Back, 44.dp, border = true) { group = null }
                        Spacer(Modifier.width(12.dp))
                        Text(group ?: "", color = Fg, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionPill(Ic.Play, "PLAY", true) { if (list.isNotEmpty()) { ctl.play(list, 0, false); onOpen() } }
                        ActionPill(Ic.Shuffle, "SHUFFLE", false) { if (list.isNotEmpty()) { ctl.play(list, list.indices.random(), true); onOpen() } }
                        ActionPill(Ic.Next, "PLAY NEXT", false) { if (list.isNotEmpty()) { ctl.playNext(list); toast(ctx, "Plays next") } }
                        ActionPill(Ic.Queue, "ADD TO QUEUE", false) { if (list.isNotEmpty()) { ctl.addToQueue(list); toast(ctx, "Added to queue") } }
                    }
                    Spacer(Modifier.height(8.dp))
                    SongList(list, ctl, onOpen, onMore, Modifier.weight(1f))
                }
            }
        }
        if (picker && pl != null) SongPicker(pl, songs, pls) { picker = false }
    }
    if (impDlg) ImportPlaylistDialog(pls, { openPl = it.id; tab = 3 }, { impDlg = false })
    if (artDlg) AddArtistDialog({}, { artDlg = false })
    if (newDialog) NameDialog("NEW PLAYLIST", "", { pls.create(it); newDialog = false }, { newDialog = false })
    if (renameDialog && pl != null) NameDialog("RENAME PLAYLIST", pl.name, { pls.rename(pl, it); renameDialog = false }, { renameDialog = false })
}

@Composable
fun SongPicker(pl: Playlist, songs: List<Song>, pls: Playlists, onDone: () -> Unit) {
    var q by remember { mutableStateOf("") }
    val shown = songs.filter { q.isBlank() || it.title.contains(q, true) || it.artist.contains(q, true) }
    Column(Modifier.fillMaxSize().background(Bg).pointerInput(Unit) { detectTapGestures { } }) {
        Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("ADD SONGS", color = Dim, fontSize = 11.sp)
                Text(pl.name, color = Fg, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Pill("DONE", true, onDone)
        }
        SearchField(q, "Search songs") { q = it }
        Spacer(Modifier.height(6.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(shown.size) { i ->
                val s = shown[i]
                Row(
                    Modifier.fillMaxWidth().clickable { pls.toggle(pl, s.id) }.padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Art(s.uri, 46.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.title, color = Fg, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.artist, color = Dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    CheckDot(s.id in pl.songs)
                }
            }
        }
    }
}
