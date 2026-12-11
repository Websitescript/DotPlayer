package com.meliora.app

import android.content.Context
import android.content.SharedPreferences
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.concurrent.TimeUnit

const val YT_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"

private class OkDownloader : Downloader() {
    private val client = OkHttpClient.Builder()
        .readTimeout(30, TimeUnit.SECONDS).connectTimeout(20, TimeUnit.SECONDS).build()

    override fun execute(request: Request): Response {
        val method = request.httpMethod()
        val data = request.dataToSend()
        val needsBody = method == "POST" || method == "PUT" || method == "PATCH"
        val body = if (needsBody) (data ?: ByteArray(0)).toRequestBody() else null
        val b = okhttp3.Request.Builder().url(request.url()).method(method, body)
        b.header("User-Agent", YT_UA)
        request.headers().forEach { (k, vs) -> b.removeHeader(k); vs.forEach { b.addHeader(k, it) } }
        client.newCall(b.build()).execute().use { r ->
            if (r.code == 429) throw ReCaptchaException("YouTube asked for a captcha", request.url())
            val text = r.body?.string() ?: ""
            return Response(r.code, r.message, r.headers.toMultimap(), text, r.request.url.toString())
        }
    }
}

/** YouTube Music support: search, stream resolving and a small persisted library of tracks. */
object Yt {
    class Track(val id: Long, val vid: String, val title: String, val artist: String, val durMs: Long, val thumb: String)

    private lateinit var sp: SharedPreferences
    private val seen = LinkedHashMap<Long, Track>()
    private val kept = LinkedHashMap<Long, Track>()
    private val artists = LinkedHashMap<String, Long>() // saved artist name -> a song id (for the avatar)
    private val sources = HashMap<Long, String>()       // playlist id -> YouTube link it was imported from
    private val urls = HashMap<String, Pair<String, Long>>()
    private val thumbs = object : android.util.LruCache<Long, ImageBitmap>(80) {}
    var version by mutableIntStateOf(0)
    /** App-wide scope so imports keep running even if the screen that started them goes away. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @Synchronized
    fun init(ctx: Context) {
        if (::sp.isInitialized) return
        sp = ctx.applicationContext.getSharedPreferences("yt", Context.MODE_PRIVATE)
        runCatching {
            val a = JSONArray(sp.getString("kept", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val t = Track(o.getLong("id"), o.getString("vid"), o.getString("t"), o.getString("a"), o.getLong("d"), o.getString("th"))
                kept[t.id] = t
            }
        }
        runCatching {
            val a = JSONArray(sp.getString("artists", "[]"))
            for (i in 0 until a.length()) { val o = a.getJSONObject(i); artists[o.getString("n")] = o.getLong("s") }
            val o = JSONObject(sp.getString("sources", "{}"))
            o.keys().forEach { k -> sources[k.toLong()] = o.getString(k) }
        }
        NewPipe.init(OkDownloader(), Localization("en", "IN"), ContentCountry("IN"))
    }

    fun idOf(vid: String): Long {
        val h = java.security.MessageDigest.getInstance("SHA-1").digest(vid.toByteArray())
        var x = 0L
        for (i in 0 until 8) x = (x shl 8) or (h[i].toLong() and 0xff)
        return x or Long.MIN_VALUE // always negative, so it never clashes with MediaStore ids
    }

    @Synchronized
    fun track(id: Long): Track? = kept[id] ?: seen[id]

    fun song(t: Track) = Song(t.id, t.title, t.artist, "YouTube Music", t.durMs, 0L)

    /** The YT library = only songs the person saved (favourites + songs inside YT playlists). */
    @Synchronized
    fun libSongs(ids: List<Long>): List<Song> = ids.filter { it < 0 }.distinct().mapNotNull { id -> (kept[id] ?: seen[id])?.let(::song) }

    @Synchronized
    fun keptSongs(): List<Song> = kept.values.toList().asReversed().map(::song)

    private fun save() {
        val a = JSONArray()
        kept.values.forEach { t ->
            a.put(JSONObject().put("id", t.id).put("vid", t.vid).put("t", t.title).put("a", t.artist).put("d", t.durMs).put("th", t.thumb))
        }
        sp.edit().putString("kept", a.toString()).apply()
    }

    /** Remembers a track for good (played, queued, favourited or put in a playlist). */
    @Synchronized
    fun keep(id: Long) {
        if (id >= 0 || kept.containsKey(id)) return
        val t = seen[id] ?: return
        kept[id] = t
        if (kept.size > 5000) kept.remove(kept.keys.first())
        save()
        version++
    }

    private fun hiRes(u: String) = u.replace(Regex("=w\\d+-h\\d+"), "=w544-h544")

    fun thumb(id: Long?): ImageBitmap? {
        if (id == null) return null
        thumbs.get(id)?.let { return it }
        val t = track(id) ?: return null
        return runCatching {
            java.net.URL(hiRes(t.thumb)).openStream().use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
        }.getOrNull()?.also { thumbs.put(id, it) }
    }

    @Synchronized
    fun register(t: Track) { seen[t.id] = t }

    private fun trackOf(s: StreamInfoItem): Track? {
        val vid = Uri.parse(s.url).getQueryParameter("v") ?: return null
        val th = s.thumbnails.maxByOrNull { img -> img.width }?.url ?: s.thumbnails.firstOrNull()?.url ?: ""
        return Track(idOf(vid), vid, s.name ?: "Untitled", s.uploaderName ?: "Unknown artist", s.duration.coerceAtLeast(0) * 1000, th)
    }

    private fun songsOf(items: List<InfoItem>): List<Song> =
        items.mapNotNull { (it as? StreamInfoItem)?.let(::trackOf) }.map { register(it); song(it) }

    suspend fun search(q: String): List<Song> = withContext(Dispatchers.IO) {
        val ex = ServiceList.YouTube.getSearchExtractor(q, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS), "")
        ex.fetchPage()
        songsOf(ex.initialPage.items)
    }

    /** Artist names matching a search (best effort - empty if YouTube won't return any). */
    suspend fun searchArtists(q: String): List<String> = withContext(Dispatchers.IO) {
        runCatching {
            val ex = ServiceList.YouTube.getSearchExtractor(q, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS), "")
            ex.fetchPage()
            ex.initialPage.items.filterIsInstance<ChannelInfoItem>().map { it.name }.filter { !it.isNullOrBlank() }.take(4)
        }.getOrDefault(emptyList())
    }

    private fun norm(s: String) = s.lowercase().removeSuffix(" - topic").filter { it.isLetterOrDigit() }

    /**
     * Songs of an artist: pages through YT Music song results for the name (two queries, up to 10 pages each)
     * and keeps only songs where this exact artist is credited. [onUpdate] gets the growing list after every page.
     */
    suspend fun artistSongs(name: String, onUpdate: (List<Song>) -> Unit): List<Song> = withContext(Dispatchers.IO) {
        val out = LinkedHashMap<Long, Song>()
        val target = norm(name)
        var lastErr: Exception? = null
        for (q in listOf(name, "$name songs")) {
            try {
                val ex = ServiceList.YouTube.getSearchExtractor(q, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS), "")
                ex.fetchPage()
                var page = ex.initialPage
                var n = 0
                while (true) {
                    songsOf(page.items).filter { s -> splitArtists(s.artist).any { norm(it) == target } }
                        .forEach { out.putIfAbsent(it.id, it) }
                    val snap = out.values.toList()
                    withContext(Dispatchers.Main) { onUpdate(snap) }
                    n++
                    if (n >= 10 || !page.hasNextPage()) break
                    page = ex.getPage(page.nextPage)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastErr = e
            }
        }
        if (out.isEmpty() && lastErr != null) throw lastErr
        out.values.toList()
    }

    /** Reads an artist / channel link (music.youtube.com or youtube.com) and returns its name and avatar. */
    suspend fun artistFromLink(input: String): Pair<String, String> = withContext(Dispatchers.IO) {
        var u = input.trim().replace("music.youtube.com", "www.youtube.com")
        if (!u.startsWith("http")) u = "https://www.youtube.com/" + (if (u.startsWith("@") || u.startsWith("channel/")) u else "channel/$u")
        val info = ChannelInfo.getInfo(u)
        val name = (info.name ?: "").removeSuffix(" - Topic").trim()
        if (name.isBlank()) throw java.io.IOException("No artist name")
        name to (info.avatars.maxByOrNull { it.width }?.url ?: "")
    }

    /** Saves an artist found from a link (no song needed - the avatar is kept as a hidden image-only entry). */
    fun saveArtistLink(name: String, avatar: String) {
        val id = idOf("artist:$name")
        synchronized(this) {
            kept[id] = Track(id, "", name, name, 0L, avatar)
            artists[name] = id
        }
        save(); saveArtists(); version++
    }

    fun splitArtists(s: String): List<String> =
        s.split(Regex(",\\s*|\\s+&\\s+|\\s+x\\s+")).map { it.trim() }.filter { it.isNotBlank() && it != "Unknown artist" }

    // ---- saved artists
    @Synchronized fun savedArtists(): List<Pair<String, Long>> = artists.entries.map { it.key to it.value }
    @Synchronized fun isArtistSaved(name: String) = artists.containsKey(name)

    fun saveArtist(name: String, songId: Long) {
        keep(songId)
        synchronized(this) { artists[name] = songId }
        saveArtists(); version++
    }

    fun removeArtist(name: String) {
        synchronized(this) { artists.remove(name) }
        saveArtists(); version++
    }

    @Synchronized private fun saveArtists() {
        val a = JSONArray()
        artists.forEach { (n, s) -> a.put(JSONObject().put("n", n).put("s", s)) }
        sp.edit().putString("artists", a.toString()).apply()
    }

    // ---- imported playlists
    class Imported(val name: String, val url: String, val tracks: List<Track>)

    @Synchronized fun source(plId: Long): String? = sources[plId]

    @Synchronized fun setSource(plId: Long, url: String?) {
        if (url == null) sources.remove(plId) else sources[plId] = url
        val o = JSONObject(); sources.forEach { (k, v) -> o.put(k.toString(), v) }
        sp.edit().putString("sources", o.toString()).apply()
    }

    /** Reads a public / unlisted YouTube (or YouTube Music) playlist from its link. */
    suspend fun importPlaylist(input: String): Imported = withContext(Dispatchers.IO) {
        val text = input.trim()
        val id = runCatching { Uri.parse(text).getQueryParameter("list") }.getOrNull()
            ?: text.takeIf { Regex("^[A-Za-z0-9_-]{10,}$").matches(it) }
            ?: throw java.io.IOException("Not a playlist link")
        val url = "https://www.youtube.com/playlist?list=$id"
        val info = PlaylistInfo.getInfo(url)
        val items = ArrayList<StreamInfoItem>(info.relatedItems)
        var next = info.nextPage
        var guard = 0
        while (next != null && items.size < 1500 && guard++ < 30) {
            val pg = PlaylistInfo.getMoreItems(ServiceList.YouTube, url, next)
            items.addAll(pg.items)
            next = if (pg.hasNextPage()) pg.nextPage else null
        }
        val tracks = items.mapNotNull { trackOf(it) }.distinctBy { it.id }
        if (tracks.isEmpty()) throw java.io.IOException("Empty playlist")
        Imported(info.name ?: "YouTube playlist", url, tracks)
    }

    /** Latest tracks for a saved source: a synced account playlist ("ytm:") or a public link. */
    suspend fun refreshTracks(src: String): List<Track> =
        if (src.startsWith("ytm:")) YtAccount.playlistTracks(src.removePrefix("ytm:")) else importPlaylist(src).tracks

    /** Saves tracks into the YT library (call from the main thread). */
    @Synchronized fun adopt(tracks: List<Track>) {
        tracks.forEach { t -> if (!kept.containsKey(t.id)) kept[t.id] = t }
        while (kept.size > 5000) kept.remove(kept.keys.first())
        save(); version++
    }

    /** Blocking: called from ExoPlayer's loading thread. */
    fun streamUrl(vid: String): String {
        urls[vid]?.takeIf { System.currentTimeMillis() - it.second < 3 * 3600_000L }?.let { return it.first }
        try {
            val info = StreamInfo.getInfo("https://www.youtube.com/watch?v=$vid")
            val a = info.audioStreams
                .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
                .maxByOrNull { it.averageBitrate } ?: throw java.io.IOException("No audio stream found")
            urls[vid] = a.content to System.currentTimeMillis()
            return a.content
        } catch (e: java.io.IOException) {
            throw e
        } catch (e: Exception) {
            throw java.io.IOException(e.message ?: "Could not load this song", e)
        }
    }
}

@Composable
fun YtToggle(yt: Boolean, onClick: () -> Unit) {
    Text(
        if (yt) "LOCAL" else "YT MUSIC", color = Fg, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.bounceClick(onClick).clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (yt) Chip else Heart).padding(horizontal = 14.dp, vertical = 9.dp)
    )
}

@Composable
fun YtSearchScreen(ctl: Ctl, onOpen: () -> Unit, onMore: (Song) -> Unit, onArtist: (String) -> Unit = {}) {
    var q by remember { mutableStateOf("") }
    var res by remember { mutableStateOf<List<Song>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var artistHits by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(q) {
        if (q.isBlank()) { res = emptyList(); artistHits = emptyList(); err = null; busy = false; return@LaunchedEffect }
        delay(600)
        busy = true; err = null
        try {
            res = Yt.search(q.trim())
            val fromSongs = res.flatMap { Yt.splitArtists(it.artist) }.groupingBy { it }.eachCount().entries
                .sortedByDescending { it.value }.map { it.key }.take(3)
            artistHits = (Yt.searchArtists(q.trim()) + fromSongs).distinct().take(4)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            err = "Couldn't load YouTube Music. Check your internet and try again."
        } finally {
            busy = false
        }
    }
    val cur = ctl.item?.mediaId
    Column(Modifier.fillMaxSize()) {
        Text("YT Music", color = Fg, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 12.dp))
        SearchField(q, "Search songs on YouTube Music") { q = it }
        Spacer(Modifier.height(8.dp))
        when {
            q.isBlank() -> EmptyHint("Search any song or artist.\nTap a result to play it, or use ⋮ to save it.")
            busy -> EmptyHint("Searching…")
            err != null -> EmptyHint(err!!)
            res.isEmpty() -> EmptyHint("Nothing found for \"$q\".")
            else -> LazyColumn(Modifier.weight(1f)) {
                items(artistHits, key = { "a:$it" }) { a ->
                    Text("ARTIST · $a", color = Fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        modifier = Modifier.fillMaxWidth().clickable { onArtist(a) }.padding(horizontal = 20.dp, vertical = 12.dp))
                }
                items(res, key = { it.id }) { s ->
                    SongRow(s, s.id.toString() == cur, ctl.playing, { ctl.play(res, res.indexOf(s)); onOpen() }, { onMore(s) })
                }
            }
        }
    }
}

@Composable
fun YtArtistScreen(name: String, ctl: Ctl, onBack: () -> Unit, onOpen: () -> Unit, onMore: (Song) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var list by remember(name) { mutableStateOf<List<Song>>(emptyList()) }
    var busy by remember(name) { mutableStateOf(true) }
    var failed by remember(name) { mutableStateOf(false) }
    LaunchedEffect(name) {
        busy = true; failed = false
        try {
            list = Yt.artistSongs(name) { list = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        } finally {
            busy = false
        }
    }
    val saved = remember(Yt.version, name) { Yt.isArtistSaved(name) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 14.dp, end = 20.dp, top = 14.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            IconBtn(Ic.Back, 44.dp, border = true, onClick = onBack)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, color = Fg, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(if (busy) "Loading songs…" else "${list.size} songs", color = Dim, fontSize = 12.sp)
            }
            Pill(if (saved) "SAVED" else "SAVE ARTIST", saved) {
                if (saved) { Yt.removeArtist(name); toast(ctx, "Artist removed") }
                else list.firstOrNull()?.let { Yt.saveArtist(name, it.id); toast(ctx, "Artist saved") }
            }
        }
        Spacer(Modifier.height(12.dp))
        when {
            list.isEmpty() && busy -> EmptyHint("Loading songs…")
            failed && list.isEmpty() -> EmptyHint("Couldn't load songs. Check your internet and try again.")
            list.isEmpty() -> EmptyHint("No songs found for this artist.")
            else -> {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionPill(Ic.Play, "PLAY ALL", true) { ctl.play(list, 0, false); onOpen() }
                    ActionPill(Ic.Shuffle, "SHUFFLE", false) { ctl.play(list, list.indices.random(), true); onOpen() }
                    ActionPill(Ic.Queue, "ADD TO QUEUE", false) { ctl.addToQueue(list); toast(ctx, "Added to queue") }
                }
                Spacer(Modifier.height(6.dp))
                SongList(list, ctl, onOpen, onMore, Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun ImportPlaylistDialog(pls: Playlists, onDone: (Playlist) -> Unit, onDismiss: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    NameDialog("IMPORT YOUTUBE PLAYLIST", "", { link ->
        onDismiss()
        toast(ctx, "Importing playlist…")
        Yt.scope.launch {
            try {
                val r = Yt.importPlaylist(link)
                Yt.adopt(r.tracks)
                val p = pls.createWith(r.name, r.tracks.map { it.id })
                Yt.setSource(p.id, r.url)
                toast(ctx, "Saved ${r.tracks.size} songs")
                onDone(p)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(ctx, "Couldn't import. Use a public or unlisted playlist link.")
            }
        }
    }, onDismiss, "paste playlist link")
}

@Composable
fun AddArtistDialog(onDone: (String) -> Unit, onDismiss: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    NameDialog("ADD ARTIST FROM LINK", "", { link ->
        onDismiss()
        toast(ctx, "Adding artist…")
        Yt.scope.launch {
            try {
                val (name, avatar) = Yt.artistFromLink(link)
                Yt.saveArtistLink(name, avatar)
                toast(ctx, "Saved $name")
                onDone(name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(ctx, "Couldn't read that artist link.")
            }
        }
    }, onDismiss, "paste artist link")
}

/** JSON backup of every playlist (local + YT), favourites and saved artists. */
fun buildExport(local: List<Song>, pls: Playlists, plsYt: Playlists, favs: Favs): String {
    val byId = local.associateBy { it.id }
    fun songJson(id: Long): JSONObject? =
        if (id < 0) Yt.track(id)?.takeIf { it.vid.isNotBlank() }?.let { t ->
            JSONObject().put("source", "youtube_music").put("title", t.title).put("artist", t.artist)
                .put("durationSec", t.durMs / 1000).put("videoId", t.vid).put("url", "https://music.youtube.com/watch?v=${t.vid}")
        } else byId[id]?.let { s ->
            JSONObject().put("source", "local").put("title", s.title).put("artist", s.artist).put("album", s.album)
                .put("durationSec", s.durationMs / 1000)
        }
    fun plJson(p: Playlist, type: String): JSONObject {
        val a = JSONArray(); p.songs.forEach { id -> songJson(id)?.let { a.put(it) } }
        return JSONObject().put("name", p.name).put("type", type).put("songs", a)
    }
    val playlists = JSONArray()
    pls.list.forEach { playlists.put(plJson(it, "local")) }
    plsYt.list.forEach { p -> playlists.put(plJson(p, "youtube_music").also { j -> Yt.source(p.id)?.let { j.put("sourceLink", it) } }) }
    val favorites = JSONArray(); favs.ids.forEach { id -> songJson(id)?.let { favorites.put(it) } }
    val artists = JSONArray(); Yt.savedArtists().forEach { (n, _) -> artists.put(JSONObject().put("name", n)) }
    return JSONObject().put("app", "Meliora").put("version", 1)
        .put("exportedAt", java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", java.util.Locale.US).format(java.util.Date()))
        .put("playlists", playlists).put("favorites", favorites).put("savedArtists", artists).toString(2)
}
