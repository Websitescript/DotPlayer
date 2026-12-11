package com.meliora.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.concurrent.TimeUnit

private const val MUSIC = "https://music.youtube.com"
private const val LOGIN_URL = "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&prompt=select_account&continue=https%3A%2F%2Fmusic.youtube.com%2F"

class AuthExpired : Exception("Session expired")

/**
 * Optional Google sign-in for YouTube Music. The person signs in on Google's own page inside a WebView;
 * the app keeps only the resulting session cookie (private app storage) and uses it to read the account's
 * history, liked songs, playlists and subscribed artists.
 */
object YtAccount {
    class PlItem(val name: String, val browseId: String)

    private lateinit var sp: SharedPreferences
    var cookie by mutableStateOf<String?>(null)
    var name by mutableStateOf("")
    private var clientVersion = "1.20250101.01.00"
    private var visitor: String? = null
    private val http = OkHttpClient.Builder().readTimeout(30, TimeUnit.SECONDS).connectTimeout(20, TimeUnit.SECONDS).build()

    val signedIn: Boolean get() = !cookie.isNullOrBlank()

    @Synchronized
    fun init(ctx: Context) {
        if (::sp.isInitialized) return
        sp = ctx.applicationContext.getSharedPreferences("yt_account", Context.MODE_PRIVATE)
        cookie = sp.getString("cookie", null)
        name = sp.getString("name", "") ?: ""
        sp.getString("cv", null)?.let { clientVersion = it }
        visitor = sp.getString("vd", null)
    }

    fun cookieValue(c: String, key: String): String? =
        c.split(';').map { it.trim() }.firstOrNull { it.startsWith("$key=") }?.substringAfter('=')?.takeIf { it.isNotEmpty() }

    fun sapisid(c: String): String? = cookieValue(c, "SAPISID") ?: cookieValue(c, "__Secure-3PAPISID")

    fun save(c: String, cv: String?, vd: String?) {
        cookie = c
        cv?.let { clientVersion = it }
        visitor = vd
        sp.edit().putString("cookie", c).putString("cv", clientVersion).putString("vd", vd).apply()
    }

    fun signOut() {
        cookie = null; name = ""
        sp.edit().clear().apply()
        runCatching {
            CookieManager.getInstance().removeAllCookies(null); CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
        }
    }

    // ---------------------------------------------------------------- InnerTube

    private fun authHeader(c: String): String? {
        val sid = sapisid(c) ?: return null
        val ts = System.currentTimeMillis() / 1000
        val h = java.security.MessageDigest.getInstance("SHA-1").digest("$ts $sid $MUSIC".toByteArray())
            .joinToString("") { "%02x".format(it) }
        return "SAPISIDHASH ${ts}_$h"
    }

    private fun post(endpoint: String, body: JSONObject, query: String = ""): JSONObject {
        val c = cookie ?: throw AuthExpired()
        val client = JSONObject().put("clientName", "WEB_REMIX").put("clientVersion", clientVersion).put("hl", "en").put("gl", "IN")
        visitor?.let { client.put("visitorData", it) }
        body.put("context", JSONObject().put("client", client))
        val rb = Request.Builder().url("$MUSIC/youtubei/v1/$endpoint?prettyPrint=false$query")
            .header("User-Agent", YT_UA).header("Cookie", c).header("Origin", MUSIC).header("Referer", "$MUSIC/")
            .header("X-Origin", MUSIC).header("X-Goog-AuthUser", "0")
            .header("X-Youtube-Client-Name", "67").header("X-Youtube-Client-Version", clientVersion)
        visitor?.let { rb.header("X-Goog-Visitor-Id", it) }
        authHeader(c)?.let { rb.header("Authorization", it) }
        val req = rb.post(body.toString().toRequestBody("application/json".toMediaType())).build()
        http.newCall(req).execute().use { r ->
            if (r.code == 401 || r.code == 403) throw AuthExpired()
            if (!r.isSuccessful) throw java.io.IOException("HTTP ${r.code}")
            return JSONObject(r.body?.string() ?: "{}")
        }
    }

    private fun browse(browseId: String): JSONObject = post("browse", JSONObject().put("browseId", browseId))

    private fun more(token: String): JSONObject {
        val t = java.net.URLEncoder.encode(token, "UTF-8")
        return post("browse", JSONObject(), "&ctoken=$t&continuation=$t&type=next")
    }

    // ---------------------------------------------------------------- JSON helpers

    private fun walk(o: Any?, f: (JSONObject) -> Unit) {
        when (o) {
            is JSONObject -> { f(o); val it = o.keys(); while (it.hasNext()) walk(o.opt(it.next()), f) }
            is JSONArray -> for (i in 0 until o.length()) walk(o.opt(i), f)
        }
    }

    private fun renderers(root: JSONObject, key: String): List<JSONObject> {
        val out = ArrayList<JSONObject>()
        walk(root) { j -> j.optJSONObject(key)?.let { out.add(it) } }
        return out
    }

    private fun firstString(root: Any?, key: String): String? {
        var found: String? = null
        walk(root) { j -> if (found == null) j.optString(key, "").takeIf { it.isNotEmpty() }?.let { found = it } }
        return found
    }

    private fun token(root: JSONObject): String? {
        var t: String? = null
        walk(root) { j ->
            if (t == null) {
                j.optJSONObject("nextContinuationData")?.optString("continuation", "")?.takeIf { it.isNotEmpty() }?.let { t = it }
                j.optJSONObject("continuationCommand")?.optString("token", "")?.takeIf { it.isNotEmpty() }?.let { t = it }
            }
        }
        return t
    }

    private fun runsOf(r: JSONObject, col: Int): JSONArray? =
        r.optJSONArray("flexColumns")?.optJSONObject(col)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")?.optJSONArray("runs")

    private fun runsText(a: JSONArray?): String = buildString { if (a != null) for (i in 0 until a.length()) append(a.optJSONObject(i)?.optString("text") ?: "") }

    private fun thumbOf(r: JSONObject): String {
        val a = r.optJSONObject("thumbnail")?.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            ?: r.optJSONObject("thumbnailRenderer")?.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        return a?.optJSONObject(a.length() - 1)?.optString("url") ?: ""
    }

    private fun secs(t: String): Long = t.split(':').mapNotNull { it.trim().toLongOrNull() }.fold(0L) { acc, v -> acc * 60 + v }

    private fun parseTrack(r: JSONObject): Yt.Track? {
        val vid = r.optJSONObject("playlistItemData")?.optString("videoId", "")?.takeIf { it.isNotEmpty() } ?: firstString(r, "videoId") ?: return null
        val title = runsText(runsOf(r, 0)).ifBlank { return null }
        val col1 = runsOf(r, 1)
        val artists = ArrayList<String>()
        var dur = 0L
        if (col1 != null) for (i in 0 until col1.length()) {
            val run = col1.optJSONObject(i) ?: continue
            val txt = run.optString("text")
            val bid = run.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId") ?: ""
            if (bid.startsWith("UC")) artists.add(txt)
            else if (Regex("^\\d+:\\d\\d(:\\d\\d)?$").matches(txt)) dur = secs(txt)
        }
        val artist = artists.joinToString(", ").ifBlank { col1?.optJSONObject(0)?.optString("text").orEmpty() }.ifBlank { "Unknown artist" }
        if (dur == 0L) {
            val fx = r.optJSONArray("fixedColumns")?.optJSONObject(0)?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
                ?.optJSONObject("text")?.optJSONArray("runs")
            dur = secs(runsText(fx))
        }
        return Yt.Track(Yt.idOf(vid), vid, title, artist, dur * 1000, thumbOf(r))
    }

    private fun tracksIn(root: JSONObject): List<Yt.Track> = renderers(root, "musicResponsiveListItemRenderer").mapNotNull(::parseTrack)

    // ---------------------------------------------------------------- data

    suspend fun fetchAccount() = withContext(Dispatchers.IO) {
        runCatching {
            val j = post("account/account_menu", JSONObject())
            var n: String? = null
            walk(j) { o -> if (n == null) o.optJSONObject("activeAccountHeaderRenderer")?.optJSONObject("accountName")?.optJSONArray("runs")
                ?.optJSONObject(0)?.optString("text")?.takeIf { it.isNotBlank() }?.let { n = it } }
            n?.let { name = it; sp.edit().putString("name", it).apply() }
        }
    }

    private fun pagedTracks(first: JSONObject, limit: Int): List<Yt.Track> {
        val out = LinkedHashMap<Long, Yt.Track>()
        var page = first
        var guard = 0
        while (guard++ < 15) {
            val before = out.size
            tracksIn(page).forEach { out.putIfAbsent(it.id, it) }
            if (out.size >= limit || out.size == before && guard > 1) break
            val t = token(page) ?: break
            page = more(t)
        }
        return out.values.toList()
    }

    private fun registerAll(t: List<Yt.Track>): List<Song> = t.map { Yt.register(it); Yt.song(it) }

    /** Recently played on the signed-in account (newest first). */
    suspend fun history(): List<Song> = withContext(Dispatchers.IO) { registerAll(pagedTracks(browse("FEmusic_history"), 100)) }

    suspend fun playlistTracks(browseId: String): List<Yt.Track> = withContext(Dispatchers.IO) { pagedTracks(browse(browseId), 600) }

    suspend fun libraryPlaylists(): List<PlItem> = withContext(Dispatchers.IO) {
        val out = LinkedHashMap<String, PlItem>()
        var page = browse("FEmusic_liked_playlists")
        var guard = 0
        while (guard++ < 6) {
            val before = out.size
            renderers(page, "musicTwoRowItemRenderer").forEach { r ->
                val id = r.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId") ?: ""
                if (id.startsWith("VL") && id != "VLLM" && id != "VLSE") {
                    val title = runsText(r.optJSONObject("title")?.optJSONArray("runs"))
                    if (title.isNotBlank()) out.putIfAbsent(id, PlItem(title, id))
                }
            }
            if (out.size == before && guard > 1) break
            page = more(token(page) ?: break)
        }
        out.values.toList()
    }

    /** Artists the account subscribes to: (name, avatar url). */
    suspend fun subscriptions(): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val out = LinkedHashMap<String, String>()
        var page = browse("FEmusic_library_corpus_artists")
        var guard = 0
        while (guard++ < 6) {
            val before = out.size
            renderers(page, "musicResponsiveListItemRenderer").forEach { r ->
                val id = r.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId") ?: ""
                val n = runsText(runsOf(r, 0)).removeSuffix(" - Topic").trim()
                if (id.startsWith("UC") && n.isNotBlank()) out.putIfAbsent(n, thumbOf(r))
            }
            if (out.size == before && guard > 1) break
            page = more(token(page) ?: break)
        }
        out.entries.map { it.key to it.value }
    }

    private suspend fun putPlaylist(pls: Playlists, key: String, title: String, tracks: List<Yt.Track>) = withContext(Dispatchers.Main) {
        Yt.adopt(tracks)
        val ids = tracks.map { it.id }
        val ex = pls.list.firstOrNull { Yt.source(it.id) == key }
        if (ex == null) { val p = pls.createWith(title, ids); Yt.setSource(p.id, key) } else pls.addMissing(ex, ids)
    }

    /** Copies liked songs, library playlists and subscribed artists into Meliora's YT library. */
    suspend fun sync(pls: Playlists, say: (String) -> Unit): String {
        var plCount = 0; var songCount = 0
        say("Syncing liked songs…")
        val liked = try { playlistTracks("VLLM") } catch (e: AuthExpired) { return "Session expired. Please sign in again." } catch (e: Exception) { emptyList() }
        if (liked.isNotEmpty()) { putPlaylist(pls, "ytm:VLLM", "Liked songs (YT Music)", liked); plCount++; songCount += liked.size }
        say("Syncing playlists…")
        val lists = try { libraryPlaylists() } catch (e: AuthExpired) { return "Session expired. Please sign in again." } catch (e: Exception) { emptyList() }
        for (p in lists.take(40)) {
            val t = try { playlistTracks(p.browseId) } catch (e: AuthExpired) { return "Session expired. Please sign in again." } catch (e: Exception) { emptyList() }
            if (t.isNotEmpty()) { putPlaylist(pls, "ytm:" + p.browseId, p.name, t); plCount++; songCount += t.size }
        }
        say("Syncing artists…")
        val arts = try { subscriptions() } catch (e: Exception) { emptyList() }
        withContext(Dispatchers.Main) { arts.forEach { (n, a) -> Yt.saveArtistLink(n, a) } }
        return "Synced $plCount playlists, $songCount songs, ${arts.size} artists"
    }
}

private fun browserUa(ua: String) = ua.replace("; wv", "").replace(Regex("Version/\\d+\\.\\d+ "), "")

private const val PROBE = "(function(){try{return JSON.stringify({v:ytcfg.get('INNERTUBE_CLIENT_VERSION'),vd:ytcfg.get('VISITOR_DATA')});}catch(e){return null;}})()"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YtLoginScreen(onClose: () -> Unit, onSignedIn: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var web by remember { mutableStateOf<WebView?>(null) }
    var ready by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { web?.destroy() } }
    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(start = 14.dp, end = 20.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Ic.Close, 44.dp, border = true, onClick = onClose)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Sign in to YouTube Music", color = Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Use Google's page below. Meliora never sees your password.", color = Dim, fontSize = 12.sp)
            }
        }
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { c ->
                runCatching { CookieManager.getInstance().removeAllCookies(null) }
                WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.userAgentString = browserUa(settings.userAgentString)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) { ready = url?.startsWith(MUSIC) == true }
                    }
                    web = this
                    loadUrl(LOGIN_URL)
                }
            }
        )
        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            ActionPill(Ic.Check, if (busy) "CONNECTING…" else "I'M SIGNED IN - CONTINUE", ready && !busy) {
                val cookie = CookieManager.getInstance().getCookie(MUSIC)
                if (cookie == null || YtAccount.sapisid(cookie) == null) { toast(ctx, "Finish signing in first"); return@ActionPill }
                busy = true
                CookieManager.getInstance().flush()
                web?.evaluateJavascript(PROBE) { raw ->
                    val cfg = runCatching { (JSONTokener(raw).nextValue() as? String)?.let { JSONObject(it) } }.getOrNull()
                    YtAccount.save(cookie, cfg?.optString("v")?.takeIf { it.isNotBlank() }, cfg?.optString("vd")?.takeIf { it.isNotBlank() })
                    onSignedIn()
                } ?: run { busy = false }
            }
        }
    }
}

/** Settings block: sign in / sync / sign out. */
@Composable
fun YtAccountSection(onLogin: () -> Unit, onSync: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Text("YOUTUBE MUSIC ACCOUNT", color = Dim, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(10.dp))
    if (YtAccount.signedIn) {
        Text(if (YtAccount.name.isNotBlank()) "Signed in as ${YtAccount.name}" else "Signed in", color = Fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text("History shows on the YT Music home. SYNC copies your liked songs, playlists and subscribed artists into Meliora.", color = Dim, fontSize = 12.sp)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionPill(Ic.Next, "SYNC NOW", true) { onSync() }
            ActionPill(Ic.Close, "SIGN OUT", false) { YtAccount.signOut(); toast(ctx, "Signed out") }
        }
    } else {
        Text("Sign in with Google to see your YouTube Music history and bring in your liked songs, playlists and artists.", color = Dim, fontSize = 12.sp)
        Spacer(Modifier.height(12.dp))
        ActionPill(Ic.Plus, "SIGN IN WITH GOOGLE", true) { onLogin() }
    }
}

@Composable
fun YtLoginBanner(onLogin: () -> Unit) {
    Row(
        Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).background(Chip).bounceClick(onLogin).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("Sign in to YouTube Music", color = Fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("See your history, liked songs, playlists and artists", color = Dim, fontSize = 12.sp)
        }
        Ico(Ic.Arrow, 22.dp, Lime)
    }
}
