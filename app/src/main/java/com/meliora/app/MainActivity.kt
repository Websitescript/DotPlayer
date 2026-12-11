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
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : androidx.activity.ComponentActivity() {
    private var ctl: Ctl? = null
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Yt.init(applicationContext)
        YtAccount.init(applicationContext)
        val c = Ctl(applicationContext)
        ctl = c
        val pls = Playlists(applicationContext)
        val plsYt = Playlists(applicationContext, "playlists_yt")
        val favs = Favs(applicationContext)
        val settings = AppSettings(applicationContext)
        setContent { App(c, pls, plsYt, favs, settings) }
    }
    override fun onStop() { ctl?.saveState(); super.onStop() }
    override fun onDestroy() { ctl?.release(); super.onDestroy() }
}

private fun audioPerm() = if (Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_AUDIO else android.Manifest.permission.READ_EXTERNAL_STORAGE
private fun hasPerm(c: Context) =
    androidx.core.content.ContextCompat.checkSelfPermission(c, audioPerm()) == android.content.pm.PackageManager.PERMISSION_GRANTED

@Composable
fun App(ctl: Ctl, pls: Playlists, plsYt: Playlists, favs: Favs, settings: AppSettings) {
    val ctx = LocalContext.current
    var splash by remember { mutableStateOf(true) }
    var granted by remember { mutableStateOf(hasPerm(ctx)) }
    var songs by remember { mutableStateOf(emptyList<Song>()) }
    var nav by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showLogin by remember { mutableStateOf(false) }
    val startSync: () -> Unit = {
        Yt.scope.launch {
            toast(ctx, "Syncing your YouTube Music…")
            YtAccount.fetchAccount()
            toast(ctx, YtAccount.sync(plsYt) { toast(ctx, it) })
        }
    }
    var addTo by remember { mutableStateOf<Long?>(null) }
    var menuSong by remember { mutableStateOf<Song?>(null) }
    var libReq by remember { mutableStateOf<LibReq?>(null) }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { granted = hasPerm(ctx) }
    val speed = remember { Animatable(0f) }
    val yt = settings.ytMode
    var ytArtist by remember { mutableStateOf<String?>(null) }
    BackHandler(ytArtist != null) { ytArtist = null }
    val curPls = if (yt) plsYt else pls
    val favIds = favs.ids.toList()
    val plIds = plsYt.list.flatMap { it.songs.toList() }
    val shown = if (yt) remember(Yt.version, favIds, plIds) { Yt.libSongs(favIds + plIds) } else songs
    val exporter = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val ok = runCatching {
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(buildExport(songs, pls, plsYt, favs).toByteArray()) } != null
            }.getOrDefault(false)
            toast(ctx, if (ok) "Playlists exported" else "Export failed")
        }
    }

    LaunchedEffect(splash) {
        if (!splash && (!granted || Build.VERSION.SDK_INT >= 33)) {
            val p = mutableListOf(audioPerm())
            if (Build.VERSION.SDK_INT >= 33) p.add(android.Manifest.permission.POST_NOTIFICATIONS)
            launcher.launch(p.toTypedArray())
        }
    }
    LaunchedEffect(granted) {
        if (granted) {
            songs = withContext(Dispatchers.IO) { loadSongs(ctx) }
            if (songs.isNotEmpty()) pls.prune(songs.map { it.id }.toSet())
        }
    }
    LaunchedEffect(shown) { ctl.library = shown }
    LaunchedEffect(ctl.item == null) { if (ctl.item == null) { open = false; showQueue = false } }
    LaunchedEffect(ctl.playing) { while (ctl.playing) { ctl.tick(); delay(250) } }
    // disc spin: eases up on play and winds down on pause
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
    val blocked = open || showQueue

    Box(Modifier.fillMaxSize().backdrop()) {
        BackHandler(nav != 0 && !blocked) { nav = 0 }
        if (!granted) {
            Column(Modifier.fillMaxSize().statusBarsPadding().padding(32.dp), verticalArrangement = Arrangement.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LogoLockup(48.dp, 30)
                }
                Spacer(Modifier.height(18.dp))
                Text("Allow access to your audio files so Meliora can show your music.", color = Dim, fontSize = 15.sp)
                Spacer(Modifier.height(24.dp))
                Pill("GRANT ACCESS", true) { launcher.launch(arrayOf(audioPerm())) }
            }
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                AnimatedContent(
                    targetState = nav,
                    modifier = Modifier.weight(1f),
                    transitionSpec = { (fadeIn(tween(280)) + slideInVertically(tween(280)) { it / 20 }) togetherWith fadeOut(tween(140)) },
                    label = "tabs"
                ) { n ->
                    if (ytArtist != null && yt) YtArtistScreen(ytArtist!!, ctl, { ytArtist = null }, { open = true }, { menuSong = it })
                    else when (n) {
                        0 -> Home(shown, ctl, curPls, { open = true }, { libReq = it; nav = 1 }, { nav = 3 }, { showSleep = true }, yt, { ytArtist = it }, { showLogin = true }) { settings.chooseYt(!yt); nav = 0; libReq = null; ytArtist = null }
                        1 -> LibraryScreen(shown, ctl, curPls, libReq, { libReq = null }, blocked, { open = true }, { menuSong = it }, yt, { ytArtist = it })
                        2 -> if (yt) YtSearchScreen(ctl, { open = true }, { menuSong = it }, { ytArtist = it }) else SearchScreen(songs, ctl, { open = true }, { menuSong = it }, { libReq = it; nav = 1 })
                        3 -> FavoritesScreen(shown, ctl, favs, { open = true }, { menuSong = it })
                        else -> SettingsScreen(settings, ctl, { showLogin = true }, startSync) { exporter.launch("meliora_playlists.json") }
                    }
                }
                AnimatedVisibility(
                    ctl.item != null,
                    enter = slideInVertically(tween(350)) { it } + fadeIn(tween(350)),
                    exit = slideOutVertically(tween(250)) { it } + fadeOut(tween(250))
                ) { Mini(ctl) { open = true } }
                NavBar(nav) { nav = it }
                Spacer(Modifier.navigationBarsPadding())
            }
        }
        AnimatedVisibility(open, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            NowPlaying(
                ctl, favs, settings.npStyle, { open = false },
                { ctl.item?.mediaId?.toLongOrNull()?.let { addTo = it } }, { showQueue = true }, { showSleep = true }
            )
        }
        AnimatedVisibility(showQueue, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            QueueScreen(ctl) { showQueue = false }
        }
        menuSong?.let { s -> SongMenu(s, ctl, favs, { addTo = s.id }, { a -> ytArtist = a }) { menuSong = null } }
        addTo?.let { id ->
            AddToDialog(id, Yt.track(id)?.title ?: songs.firstOrNull { it.id == id }?.title ?: ctl.item?.mediaMetadata?.title?.toString() ?: "", if (id < 0) plsYt else pls) { addTo = null }
        }
        if (showSleep) SleepSheet { showSleep = false }
        if (showLogin) {
            BackHandler { showLogin = false }
            YtLoginScreen({ showLogin = false }) { showLogin = false; startSync() }
        }
        // registered last so they win over the screens' own back handlers
        BackHandler(open) { open = false }
        BackHandler(showQueue) { showQueue = false }
        AnimatedVisibility(splash, enter = EnterTransition.None, exit = fadeOut(tween(450))) { Splash { splash = false } }
    }
}
