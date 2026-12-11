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

data class LibReq(val tab: Int, val name: String?, val plId: Long? = null)

@Composable
fun Modifier.appear(delayMs: Int = 0): Modifier {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        a.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
    }
    return this.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 40f }
}

@Composable
fun SectionHeader(title: String, onMore: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, top = 22.dp, bottom = 10.dp).appear(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = Fg, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        IconBtn(Ic.Arrow, 38.dp, icon = 21.dp, onClick = onMore)
    }
}

@Composable
fun SongCard(s: Song, delayMs: Int, onClick: () -> Unit) {
    Box(Modifier.appear(delayMs).bounceClick(onClick).width(152.dp).height(204.dp).clip(RoundedCornerShape(24.dp))) {
        ArtBox(s.uri, Modifier.fillMaxSize(), px = 420)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color(0xD9000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            Text(s.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.artist, color = Color(0xB3FFFFFF), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun PlaylistCard(p: Playlist, first: Song?, delayMs: Int, onOpen: () -> Unit, onPlay: () -> Unit) {
    Box(Modifier.appear(delayMs).bounceClick(onOpen).width(150.dp).height(150.dp).clip(RoundedCornerShape(24.dp))) {
        ArtBox(first?.uri, Modifier.fillMaxSize(), px = 380)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color(0xD9000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            Text(p.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${p.songs.size} songs", color = Color(0xB3FFFFFF), fontSize = 12.sp)
        }
        Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
            IconBtn(Ic.Play, 36.dp, OnLime, Lime, icon = 17.dp, onClick = onPlay)
        }
    }
}

@Composable
fun NewPlaylistCard(onClick: () -> Unit) {
    Column(
        Modifier.appear().bounceClick(onClick).width(150.dp).height(150.dp).clip(RoundedCornerShape(24.dp))
            .background(Chip).border(1.dp, Faint, RoundedCornerShape(24.dp)),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(Lime), contentAlignment = Alignment.Center) { Ico(Ic.Plus, 24.dp, OnLime) }
        Text("New playlist", color = Fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
fun ImportPlaylistCard(onClick: () -> Unit) {
    Column(
        Modifier.appear().bounceClick(onClick).width(150.dp).height(150.dp).clip(RoundedCornerShape(24.dp))
            .background(Chip).border(1.dp, Faint, RoundedCornerShape(24.dp)),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(Lime), contentAlignment = Alignment.Center) { Ico(Ic.Queue, 24.dp, OnLime) }
        Text("Import from link", color = Fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
fun AlbumCard(name: String, first: Song, count: Int, delayMs: Int, onClick: () -> Unit) {
    Box(Modifier.appear(delayMs).bounceClick(onClick).width(264.dp).height(158.dp).clip(RoundedCornerShape(26.dp))) {
        ArtBox(first.uri, Modifier.fillMaxSize(), px = 520)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xC0000000), 1f to Color(0x30000000))))
        Column(Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = 14.dp, end = 16.dp)) {
            Text(name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${first.artist} · $count songs", color = Color(0xB3FFFFFF), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        Box(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
            IconBtn(Ic.Arrow, 38.dp, Color.White, Color(0x55000000), icon = 19.dp, onClick = onClick)
        }
    }
}

@Composable
fun Home(
    songs: List<Song>, ctl: Ctl, pls: Playlists, onOpen: () -> Unit, onOpenLib: (LibReq) -> Unit,
    onFav: () -> Unit, onSleep: () -> Unit, yt: Boolean = false, onYtArtist: (String) -> Unit = {}, onYtLogin: () -> Unit = {}, onToggleYt: () -> Unit = {}
) {
    // filter: null = All, (0, name) = artist, (1, name) = genre
    var sel by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var newDlg by remember { mutableStateOf(false) }
    var impDlg by remember { mutableStateOf(false) }
    var artDlg by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ytVer = if (yt) Yt.version else 0
    val history by produceState(emptyList<Song>(), yt, YtAccount.cookie) {
        value = if (yt && YtAccount.signedIn) runCatching { YtAccount.history() }.getOrDefault(emptyList()) else emptyList()
    }
    val savedArtists = remember(yt, ytVer) { if (yt) Yt.savedArtists() else emptyList() }
    val byId = remember(songs) { songs.associateBy { it.id } }
    val chipArtists = remember(songs, savedArtists) {
        if (yt) savedArtists.map { it.first } else songs.groupBy { it.artist }.entries.filter { it.key != "Unknown artist" }
            .sortedByDescending { it.value.size }.take(8).map { it.key }
    }
    val chipGenres = remember(songs, yt) {
        if (yt) emptyList() else songs.map { it.genre }.filter { it.isNotBlank() && !it.startsWith("<") }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(5).map { it.key }
    }
    val pool = remember(songs, sel) {
        val f = sel
        when {
            f == null -> songs
            f.first == 0 -> songs.filter { it.artist == f.second }
            else -> songs.filter { it.genre == f.second }
        }
    }
    val plays = ctl.plays
    val hasPlays = pool.any { (plays[it.id] ?: 0) > 0 }
    val popular = remember(pool, plays, hasPlays) {
        if (hasPlays) pool.filter { (plays[it.id] ?: 0) > 0 }.sortedByDescending { plays[it.id] ?: 0 }.take(12)
        else pool.sortedByDescending { it.added }.take(12)
    }
    val artists = remember(pool) {
        pool.groupBy { it.artist }.entries.sortedByDescending { it.value.size }.take(10).map { it.key to it.value.first() }
    }
    val albums = remember(pool) {
        pool.groupBy { it.album }.entries.sortedByDescending { e -> e.value.maxOf { s -> s.added } }.take(8)
            .map { Triple(it.key, it.value.first(), it.value.size) }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 14.dp, bottom = 14.dp).appear(), verticalAlignment = Alignment.CenterVertically) {
                LogoLockup(40.dp, 26)
                Spacer(Modifier.weight(1f))
                YtToggle(yt, onToggleYt)
                Spacer(Modifier.width(6.dp))
                IconBtn(Ic.Heart, 44.dp, icon = 24.dp, onClick = onFav)
                IconBtn(Ic.Timer, 44.dp, if (SleepTimer.active) Lime else Fg, icon = 24.dp, onClick = onSleep)
            }
        }
        item {
            LazyRow(Modifier.appear(80), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                item { Pill("All", sel == null) { sel = null } }
                items(chipArtists) { a -> Pill(a, sel == (0 to a)) { sel = 0 to a } }
                items(chipGenres) { g -> Pill(g, sel == (1 to g)) { sel = 1 to g } }
            }
        }
        if (yt) {
            if (!YtAccount.signedIn) item { YtLoginBanner(onYtLogin) }
            else if (history.isNotEmpty()) {
                item { SectionHeader("Recently Played") {} }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        itemsIndexed(history.take(30)) { i, s -> SongCard(s, (i * 60).coerceAtMost(360)) { ctl.play(history, i); onOpen() } }
                    }
                }
            }
        }
        if (songs.isEmpty()) {
            item { EmptyHint(if (yt) "Your YT Music library is empty.\nOpen Search, play a song and it shows up here." else "No music found on this phone yet.\nAdd some songs and reopen Meliora.") }
        }
        if (popular.isNotEmpty()) {
            item { SectionHeader(if (hasPlays) "Popular Songs" else "Recently Added") { onOpenLib(LibReq(0, null)) } }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    itemsIndexed(popular) { i, s -> SongCard(s, (i * 60).coerceAtMost(360)) { ctl.play(popular, i); onOpen() } }
                }
            }
        }
        item { SectionHeader("Playlists") { onOpenLib(LibReq(3, null)) } }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                item { NewPlaylistCard { newDlg = true } }
                if (yt) item { ImportPlaylistCard { impDlg = true } }
                itemsIndexed(pls.list, key = { _, p -> p.id }) { i, p ->
                    PlaylistCard(
                        p, p.songs.firstNotNullOfOrNull { byId[it] }, ((i + 1) * 60).coerceAtMost(360),
                        { onOpenLib(LibReq(3, null, p.id)) },
                        { val l = p.songs.mapNotNull { byId[it] }; if (l.isNotEmpty()) { ctl.play(l, 0, false); onOpen() } }
                    )
                }
            }
        }
        if (yt || artists.isNotEmpty()) {
            val favArtists: List<Pair<String, Uri?>> =
                if (yt) savedArtists.map { (n, id) -> n to songUri(id) } else artists.map { (n, s) -> n to s.uri }
            item { SectionHeader("Favorite Artists") { if (!yt) onOpenLib(LibReq(2, null)) } }
            if (yt && favArtists.isEmpty()) {
                item { Text("Add an artist with a link, or save one from a song's ⋮ menu.", color = Dim, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
            }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (yt) item {
                        Column(Modifier.appear().bounceClick { artDlg = true }.width(84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(78.dp).clip(CircleShape).background(Chip).border(1.dp, Faint, CircleShape), contentAlignment = Alignment.Center) { Ico(Ic.Plus, 28.dp, Lime) }
                            Text("Add link", color = Fg, fontSize = 13.sp, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                    itemsIndexed(favArtists) { i, (name, u) ->
                        Column(
                            Modifier.appear((i * 50).coerceAtMost(300)).bounceClick { if (yt) onYtArtist(name) else onOpenLib(LibReq(2, name)) }.width(84.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            ArtBox(u, Modifier.size(78.dp), CircleShape, 260)
                            Text(name, color = Fg, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
            }
        }
        if (albums.isNotEmpty() && !yt) {
            item { SectionHeader("New Collection") { onOpenLib(LibReq(1, null)) } }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    itemsIndexed(albums) { i, (name, first, count) ->
                        AlbumCard(name, first, count, (i * 60).coerceAtMost(300)) { onOpenLib(LibReq(1, name)) }
                    }
                }
            }
        }
    }
    if (impDlg) ImportPlaylistDialog(pls, { onOpenLib(LibReq(3, null, it.id)) }, { impDlg = false })
    if (artDlg) AddArtistDialog({}, { artDlg = false })
    if (newDlg) {
        NameDialog("NEW PLAYLIST", "", { val p = pls.create(it); newDlg = false; onOpenLib(LibReq(3, null, p.id)) }, { newDlg = false })
    }
}

@Composable
fun FavoritesScreen(songs: List<Song>, ctl: Ctl, favs: Favs, onOpen: () -> Unit, onMore: (Song) -> Unit) {
    val byId = remember(songs) { songs.associateBy { it.id } }
    val list = favs.ids.mapNotNull { byId[it] }
    Column(Modifier.fillMaxSize()) {
        Text("Favorites", color = Fg, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 20.dp, top = 18.dp))
        Text("${list.size} songs", color = Dim, fontSize = 13.sp, modifier = Modifier.padding(start = 20.dp, top = 2.dp, bottom = 12.dp))
        if (list.isEmpty()) {
            EmptyHint("No favorites yet.\nTap the heart on any song to add it here.")
        } else {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionPill(Ic.Play, "PLAY ALL", true) { ctl.play(list, 0, false); onOpen() }
                ActionPill(Ic.Shuffle, "SHUFFLE", false) { ctl.play(list, list.indices.random(), true); onOpen() }
            }
            Spacer(Modifier.height(6.dp))
            SongList(list, ctl, onOpen, onMore, Modifier.weight(1f))
        }
    }
}

@Composable
fun SearchScreen(
    songs: List<Song>, ctl: Ctl, onOpen: () -> Unit, onMore: (Song) -> Unit, onOpenLib: (LibReq) -> Unit
) {
    var q by remember { mutableStateOf("") }
    val res = remember(q, songs) {
        if (q.isBlank()) emptyList()
        else songs.filter { it.title.contains(q, true) || it.artist.contains(q, true) || it.album.contains(q, true) }
    }
    val albums = remember(q, songs) { if (q.isBlank()) emptyList() else songs.map { it.album }.distinct().filter { it.contains(q, true) }.take(6) }
    val artists = remember(q, songs) { if (q.isBlank()) emptyList() else songs.map { it.artist }.distinct().filter { it.contains(q, true) }.take(6) }
    val cur = ctl.item?.mediaId
    Column(Modifier.fillMaxSize()) {
        Text("Search", color = Fg, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 12.dp))
        SearchField(q, "Songs, albums, artists") { q = it }
        Spacer(Modifier.height(8.dp))
        if (q.isBlank()) {
            EmptyHint("Type to search your music.")
        } else if (res.isEmpty() && albums.isEmpty() && artists.isEmpty()) {
            EmptyHint("Nothing found for \"$q\".")
        } else {
            LazyColumn(Modifier.weight(1f)) {
                if (artists.isNotEmpty()) {
                    item { Text("ARTISTS", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp)) }
                    items(artists) { a ->
                        Text(a, color = Fg, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().clickable { onOpenLib(LibReq(2, a)) }.padding(horizontal = 20.dp, vertical = 12.dp))
                    }
                }
                if (albums.isNotEmpty()) {
                    item { Text("ALBUMS", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp)) }
                    items(albums) { a ->
                        Text(a, color = Fg, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().clickable { onOpenLib(LibReq(1, a)) }.padding(horizontal = 20.dp, vertical = 12.dp))
                    }
                }
                if (res.isNotEmpty()) {
                    item { Text("SONGS", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp)) }
                    items(res.size.coerceAtMost(60)) { i ->
                        val s = res[i]
                        SongRow(s, s.id.toString() == cur, ctl.playing, { ctl.play(res, i); onOpen() }, { onMore(s) })
                    }
                }
            }
        }
    }
}
