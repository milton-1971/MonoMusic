package com.miltondey.mono

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun Track.item() = MediaItem.Builder().setUri(url).setMediaId(id)
    .setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(artist).build()).build()

private fun MediaItem.toTrack() = Track(
    mediaId, mediaMetadata.title?.toString() ?: "", mediaMetadata.artist?.toString() ?: "",
    localConfiguration?.uri?.toString() ?: ""
)

private fun playList(l: List<Track>, i: Int) {
    Pl.exo.setMediaItems(l.map { it.item() }, i, 0L)
    Pl.exo.prepare()
    Pl.exo.play()
}

private fun fmt(ms: Long): String {
    val s = ms / 1000
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        startService(Intent(this, PlayerService::class.java))
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) { MonoApp() }
            }
        }
    }
}

@Composable
fun TrackList(l: List<Track>, favs: List<Track>, onFav: (Track) -> Unit, onAdd: (Track) -> Unit) {
    if (l.isEmpty()) {
        Text("Nothing here yet.", Modifier.padding(24.dp))
        return
    }
    LazyColumn {
        itemsIndexed(l) { i, t ->
            Row(
                Modifier.fillMaxWidth().clickable { playList(l, i) }.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(t.title, maxLines = 1, fontWeight = FontWeight.Bold)
                    Text(t.artist, maxLines = 1, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { onFav(t) }) { Text(if (favs.any { it.id == t.id }) "♥" else "♡") }
                TextButton(onClick = { onAdd(t) }) { Text("+") }
            }
        }
    }
}

@Composable
fun MonoApp() {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(listOf<Track>()) }
    var loading by remember { mutableStateOf(false) }
    val favs = remember { mutableStateListOf<Track>().apply { addAll(Store.loadList("favs")) } }
    val names = remember { mutableStateListOf<String>().apply { addAll(Store.playlistNames()) } }
    var openPl by remember { mutableStateOf<String?>(null) }
    var plTracks by remember { mutableStateOf(listOf<Track>()) }
    var newName by remember { mutableStateOf("") }
    var pickFor by remember { mutableStateOf<Track?>(null) }
    var full by remember { mutableStateOf(false) }
    var cur by remember { mutableStateOf(Pl.exo.currentMediaItem) }
    var playing by remember { mutableStateOf(Pl.exo.isPlaying) }

    DisposableEffect(Unit) {
        val l = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                cur = player.currentMediaItem
                playing = player.isPlaying
            }
        }
        Pl.exo.addListener(l)
        onDispose { Pl.exo.removeListener(l) }
    }

    fun toggleFav(t: Track) {
        val e = favs.firstOrNull { it.id == t.id }
        if (e != null) favs.remove(e) else favs.add(t)
        Store.saveList("favs", favs.toList())
    }

    fun doSearch() {
        if (query.isBlank()) return
        scope.launch {
            loading = true
            results = withContext(Dispatchers.IO) { Api.search(query.trim()) }
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Text("Mono Music", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 40.dp, bottom = 8.dp))
        TabRow(selectedTabIndex = tab) {
            listOf("Search", "Favorites", "Playlists").forEachIndexed { i, n ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(n) })
            }
        }
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> Column {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        placeholder = { Text("Search songs or artists") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { doSearch() }),
                        modifier = Modifier.fillMaxWidth().padding(12.dp)
                    )
                    if (loading) CircularProgressIndicator(Modifier.padding(16.dp).align(Alignment.CenterHorizontally))
                    TrackList(results, favs, { toggleFav(it) }, { pickFor = it })
                }
                1 -> TrackList(favs, favs, { toggleFav(it) }, { pickFor = it })
                else -> if (openPl == null) {
                    Column {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(value = newName, onValueChange = { newName = it }, singleLine = true,
                                placeholder = { Text("New playlist") }, modifier = Modifier.weight(1f))
                            Button(onClick = {
                                val n = newName.trim()
                                if (n.isNotEmpty() && !names.contains(n)) { names.add(n); Store.saveNames(names.toList()); newName = "" }
                            }, modifier = Modifier.padding(start = 8.dp)) { Text("Create") }
                        }
                        LazyColumn {
                            itemsIndexed(names.toList()) { _, n ->
                                Row(Modifier.fillMaxWidth().clickable { openPl = n; plTracks = Store.loadList("pl_$n") }
                                    .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(n, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                                    TextButton(onClick = { names.remove(n); Store.saveNames(names.toList()) }) { Text("✕") }
                                }
                            }
                        }
                    }
                } else {
                    Column {
                        TextButton(onClick = { openPl = null }) { Text("‹ ${openPl}") }
                        TrackList(plTracks, favs, { toggleFav(it) }, { pickFor = it })
                    }
                }
            }
        }
        val c = cur
        if (c != null) {
            Row(Modifier.fillMaxWidth().clickable { full = true }.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(c.mediaMetadata.title?.toString() ?: "", maxLines = 1, fontWeight = FontWeight.Bold)
                    Text(c.mediaMetadata.artist?.toString() ?: "", maxLines = 1, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { if (playing) Pl.exo.pause() else Pl.exo.play() }) { Text(if (playing) "⏸" else "▶") }
            }
        }
    }

    if (full) FullPlayer(cur, playing, { full = false }, { pickFor = it })

    val pf = pickFor
    if (pf != null) {
        AlertDialog(
            onDismissRequest = { pickFor = null },
            confirmButton = { TextButton(onClick = { pickFor = null }) { Text("Close") } },
            title = { Text("Add to playlist") },
            text = {
                if (names.isEmpty()) Text("Create a playlist in the Playlists tab first.")
                else Column {
                    names.forEach { n ->
                        TextButton(onClick = {
                            val l = Store.loadList("pl_$n")
                            if (l.none { it.id == pf.id }) { l.add(pf); Store.saveList("pl_$n", l) }
                            if (openPl == n) plTracks = l
                            pickFor = null
                        }) { Text(n) }
                    }
                }
            }
        )
    }
}

@Composable
fun FullPlayer(cur: MediaItem?, playing: Boolean, onClose: () -> Unit, onAdd: (Track) -> Unit) {
    var pos by remember { mutableStateOf(0L) }
    var dur by remember { mutableStateOf(0L) }
    var seeking by remember { mutableStateOf(false) }
    var seekV by remember { mutableStateOf(0f) }
    var panel by remember { mutableStateOf(0) }
    var shuf by remember { mutableStateOf(Pl.exo.shuffleModeEnabled) }
    var rep by remember { mutableStateOf(Pl.exo.repeatMode) }
    var lyr by remember(cur?.mediaId) { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            if (!seeking) {
                pos = Pl.exo.currentPosition
                dur = Pl.exo.duration.coerceAtLeast(0L)
            }
            delay(500)
        }
    }
    LaunchedEffect(cur?.mediaId, panel) {
        if (panel == 1 && lyr == null && cur != null) {
            val t = cur.mediaMetadata.title?.toString() ?: ""
            val a = cur.mediaMetadata.artist?.toString() ?: ""
            lyr = withContext(Dispatchers.IO) { Api.lyrics(t, a) } ?: "No lyrics found for this song."
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(24.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onClose) { Text("⌄ Close") }
                    TextButton(onClick = { cur?.let { onAdd(it.toTrack()) } }) { Text("+ Playlist") }
                }
                Text(cur?.mediaMetadata?.title?.toString() ?: "", fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                Text(cur?.mediaMetadata?.artist?.toString() ?: "", style = MaterialTheme.typography.bodyMedium)
                Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp)) {
                    when (panel) {
                        1 -> Text(lyr ?: "Loading lyrics…", Modifier.verticalScroll(rememberScrollState()))
                        2 -> Column(Modifier.verticalScroll(rememberScrollState())) {
                            val e = Pl.eq
                            if (e == null) Text("Equalizer not available on this device.")
                            else {
                                val r = e.bandLevelRange
                                for (b in 0 until e.numberOfBands) {
                                    var v by remember { mutableStateOf(e.getBandLevel(b.toShort()).toFloat()) }
                                    Text("${e.getCenterFreq(b.toShort()) / 1000} Hz")
                                    Slider(value = v, onValueChange = { v = it; e.setBandLevel(b.toShort(), it.toInt().toShort()) },
                                        valueRange = r[0].toFloat()..r[1].toFloat())
                                }
                            }
                        }
                        3 -> Column {
                            Text("Sleep timer")
                            Row {
                                listOf(0 to "Off", 15 to "15m", 30 to "30m", 60 to "60m").forEach { (m, n) ->
                                    OutlinedButton(onClick = { Sleep.set(m) }, modifier = Modifier.padding(end = 6.dp)) { Text(n) }
                                }
                            }
                        }
                    }
                }
                Row {
                    TextButton(onClick = { panel = if (panel == 1) 0 else 1 }) { Text("Lyrics") }
                    TextButton(onClick = { panel = if (panel == 2) 0 else 2 }) { Text("Equalizer") }
                    TextButton(onClick = { panel = if (panel == 3) 0 else 3 }) { Text("Sleep") }
                }
                Slider(
                    value = if (seeking) seekV else if (dur > 0) pos.toFloat() / dur else 0f,
                    onValueChange = { seeking = true; seekV = it },
                    onValueChangeFinished = { Pl.exo.seekTo((seekV * dur).toLong()); seeking = false }
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(fmt(pos)); Text(fmt(dur))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { shuf = !shuf; Pl.exo.shuffleModeEnabled = shuf }) { Text(if (shuf) "Shuffle ✓" else "Shuffle") }
                    TextButton(onClick = { Pl.exo.seekToPreviousMediaItem() }) { Text("⏮", fontSize = 26.sp) }
                    TextButton(onClick = { if (playing) Pl.exo.pause() else Pl.exo.play() }) { Text(if (playing) "⏸" else "▶", fontSize = 32.sp) }
                    TextButton(onClick = { Pl.exo.seekToNextMediaItem() }) { Text("⏭", fontSize = 26.sp) }
                    TextButton(onClick = {
                        rep = when (rep) { Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL; Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF }
                        Pl.exo.repeatMode = rep
                    }) { Text(when (rep) { Player.REPEAT_MODE_ALL -> "Repeat all"; Player.REPEAT_MODE_ONE -> "Repeat 1"; else -> "Repeat" }) }
                }
            }
        }
    }
}
