package com.meliora.app

import android.content.Context
import android.content.SharedPreferences
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.background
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
import kotlinx.coroutines.Dispatchers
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
    private val urls = HashMap<String, Pair<String, Long>>()
    private val thumbs = object : android.util.LruCache<Long, ImageBitmap>(80) {}
    var version by mutableIntStateOf(0)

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
        NewPipe.init(OkDownloader(), Localization("en", "IN"), ContentCountry("IN"))
    }

    fun idOf(vid: String): Long {
        val h = java.security.MessageDigest.getInstance("SHA-1").digest(vid.toByteArray())
        var x = 0L
        for (i in 0 until 8) x = (x shl 8) or (h[i].toLong() and 0xff)
        return x or Long.MIN_VALUE // always negative, so it never clashes with MediaStore ids
    }

    fun track(id: Long): Track? = kept[id] ?: seen[id]

    fun song(t: Track) = Song(t.id, t.title, t.artist, "YouTube Music", t.durMs, 0L)

    fun keptSongs(): List<Song> = kept.values.toList().asReversed().map(::song)

    private fun save() {
        val a = JSONArray()
        kept.values.forEach { t ->
            a.put(JSONObject().put("id", t.id).put("vid", t.vid).put("t", t.title).put("a", t.artist).put("d", t.durMs).put("th", t.thumb))
        }
        sp.edit().putString("kept", a.toString()).apply()
    }

    /** Remembers a track for good (played, queued, favourited or put in a playlist). */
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

    suspend fun search(q: String): List<Song> = withContext(Dispatchers.IO) {
        val ex = ServiceList.YouTube.getSearchExtractor(q, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS), "")
        ex.fetchPage()
        val out = ArrayList<Song>()
        for (it in ex.initialPage.items) {
            val s = it as? StreamInfoItem ?: continue
            val vid = Uri.parse(s.url).getQueryParameter("v") ?: continue
            val th = s.thumbnails.maxByOrNull { img -> img.width }?.url ?: s.thumbnails.firstOrNull()?.url ?: ""
            val t = Track(idOf(vid), vid, s.name ?: "Untitled", s.uploaderName ?: "Unknown artist", s.duration.coerceAtLeast(0) * 1000, th)
            seen[t.id] = t
            out.add(song(t))
        }
        if (seen.size > 600) seen.keys.take(150).filter { !kept.containsKey(it) }.forEach { seen.remove(it) }
        out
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
fun YtSearchScreen(ctl: Ctl, onOpen: () -> Unit, onMore: (Song) -> Unit) {
    var q by remember { mutableStateOf("") }
    var res by remember { mutableStateOf<List<Song>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(q) {
        if (q.isBlank()) { res = emptyList(); err = null; busy = false; return@LaunchedEffect }
        delay(600)
        busy = true; err = null
        try {
            res = Yt.search(q.trim())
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
                items(res, key = { it.id }) { s ->
                    SongRow(s, s.id.toString() == cur, ctl.playing, { ctl.play(res, res.indexOf(s)); onOpen() }, { onMore(s) })
                }
            }
        }
    }
}
