package com.yuuki.song

import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.widget.ImageView
import android.widget.VideoView
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Slider
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

private data class Song(val id: Long, val title: String, val artist: String, val uri: Uri)

private val Ink = Color(0xFF070817)
private val Lavender = Color(0xFFC5B5FF)
private val Aqua = Color(0xFF8BEAF4)
private val SoftWhite = Color(0xFFF9F7FF)
private val Muted = Color(0xFFC4BEDB)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        window.decorView.systemUiVisibility =
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        setContent { MaterialTheme { YuukiSongApp() } }
    }
}

@Composable
private fun YuukiSongApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val songs = remember { mutableStateListOf<Song>() }
    val favorites = remember { mutableStateListOf<Long>() }
    val permissionName = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    var permissionGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, permissionName) == PackageManager.PERMISSION_GRANTED)
    }
    var currentSong by remember { mutableStateOf<Song?>(null) }
    var playing by remember { mutableStateOf(false) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var search by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf("Todo") }
    val preferences = remember { context.getSharedPreferences("yuuki_visual_settings", android.content.Context.MODE_PRIVATE) }
    var backgroundUri by remember { mutableStateOf(preferences.getString("background_uri", null)) }
    var backgroundKind by remember { mutableStateOf(preferences.getString("background_kind", "none") ?: "none") }
    var blurAmount by remember { mutableStateOf(preferences.getFloat("blur_amount", 10f)) }
    var darkness by remember { mutableStateOf(preferences.getFloat("darkness", 0.42f)) }
    var showSettings by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            backgroundUri = uri.toString()
            backgroundKind = "image"
            preferences.edit().putString("background_uri", backgroundUri).putString("background_kind", backgroundKind).apply()
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            backgroundUri = uri.toString()
            backgroundKind = "video"
            preferences.edit().putString("background_uri", backgroundUri).putString("background_kind", backgroundKind).apply()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permissionGranted = it
    }

    fun scanLibrary() {
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val projection = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST)
        val found = mutableListOf<Song>()
        context.contentResolver.query(
            collection, projection, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                found += Song(
                    id,
                    cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "Canción sin título",
                    cursor.getString(artistCol)?.takeUnless { it.isNullOrBlank() || it == "<unknown>" } ?: "Artista desconocido",
                    ContentUris.withAppendedId(collection, id)
                )
            }
        }
        songs.clear()
        songs.addAll(found)
    }

    fun releasePlayer() {
        player?.let { old ->
            runCatching { if (old.isPlaying) old.pause() }
            runCatching { old.stop() }
            old.release()
        }
        player = null
        playing = false
    }

    fun startSong(song: Song) {
        releasePlayer()
        currentSong = song
        val created = runCatching { MediaPlayer.create(context, song.uri) }.getOrNull()
        if (created == null) {
            playing = false
            return
        }
        player = created
        created.setOnCompletionListener { playing = false }
        created.start()
        playing = true
    }

    LaunchedEffect(permissionGranted) { if (permissionGranted) scanLibrary() }
    DisposableEffect(Unit) { onDispose { releasePlayer() } }

    val visibleSongs = songs.filter { song ->
        (song.title.contains(search, true) || song.artist.contains(search, true)) &&
            (selectedTab == "Todo" || song.id in favorites)
    }

    val ambient = rememberInfiniteTransition(label = "liquid-ambient")
    val glow by ambient.animateFloat(0.18f, 0.43f, infiniteRepeatable(tween(4200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow")
    val drift by ambient.animateFloat(-22f, 22f, infiniteRepeatable(tween(7000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "drift")
    val shimmer by ambient.animateFloat(0.12f, 0.30f, infiniteRepeatable(tween(3100), RepeatMode.Reverse), label = "shimmer")

    Surface(Modifier.fillMaxSize(), color = Ink) {
        Box(Modifier.fillMaxSize()) {
            // Fondo elegido por el usuario. El vídeo se reproduce en silencio y en bucle.
            if (backgroundUri != null && backgroundKind == "image") {
                AndroidView(
                    factory = { viewContext -> ImageView(viewContext).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setImageURI(Uri.parse(backgroundUri)) } },
                    update = { it.setImageURI(Uri.parse(backgroundUri)) },
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        if (Build.VERSION.SDK_INT >= 31 && blurAmount > 0f) renderEffect = android.graphics.RenderEffect.createBlurEffect(blurAmount * 1.8f, blurAmount * 1.8f, android.graphics.Shader.TileMode.CLAMP).asComposeRenderEffect()
                    }
                )
            } else if (backgroundUri != null && backgroundKind == "video") {
                AndroidView(
                    factory = { viewContext -> VideoView(viewContext).apply {
                        setVideoURI(Uri.parse(backgroundUri))
                        setOnPreparedListener { media -> media.isLooping = true; media.setVolume(0f, 0f); start() }
                    } },
                    update = { view -> if (view.tag != backgroundUri) { view.tag = backgroundUri; view.setVideoURI(Uri.parse(backgroundUri)); view.setOnPreparedListener { media -> media.isLooping = true; media.setVolume(0f, 0f); view.start() } } },
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        if (Build.VERSION.SDK_INT >= 31 && blurAmount > 0f) renderEffect = android.graphics.RenderEffect.createBlurEffect(blurAmount * 1.8f, blurAmount * 1.8f, android.graphics.Shader.TileMode.CLAMP).asComposeRenderEffect()
                    }
                )
            }
            // Real GPU blur of the animated ambient-light layer. The glass panels sit above it.
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        renderEffect = android.graphics.RenderEffect
                            .createBlurEffect(76f, 76f, android.graphics.Shader.TileMode.CLAMP)
                            .asComposeRenderEffect()
                    }
                    .background(Brush.linearGradient(listOf(Color(0xFF090A20).copy(alpha = 0.48f), Color(0xFF17102F).copy(alpha = 0.44f), Color(0xFF082638).copy(alpha = 0.42f))))
            ) {
                Box(Modifier.offset(x = 145.dp + drift.dp, y = 65.dp).size(260.dp).clip(CircleShape).background(Color(0xFF765BFF).copy(alpha = glow)))
                Box(Modifier.offset(x = (-105).dp, y = 350.dp - drift.dp).size(250.dp).clip(CircleShape).background(Color(0xFF21D7E5).copy(alpha = glow * 0.58f)))
                Box(Modifier.offset(x = 80.dp, y = 620.dp).size(190.dp).clip(CircleShape).background(Color(0xFFB36BFF).copy(alpha = shimmer)))
            }
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = darkness)))

            Column(Modifier.fillMaxSize().padding(top = 38.dp, start = 19.dp, end = 19.dp, bottom = 13.dp)) {
                Header { showSettings = !showSettings }
                if (showSettings) {
                    Spacer(Modifier.height(12.dp))
                    GlassSurface(Modifier.fillMaxWidth(), radius = 24.dp, padding = 14.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Text("PERSONALIZACIÓN", color = Aqua, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.6.sp)
                            Text("Elige el ambiente de tu música", color = SoftWhite, fontSize = 13.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TabPill("Foto", false) { imagePicker.launch(arrayOf("image/*")) }
                                TabPill("Vídeo MP4", false) { videoPicker.launch(arrayOf("video/mp4", "video/*")) }
                                TabPill("Original", false) {
                                    backgroundUri = null; backgroundKind = "none"
                                    preferences.edit().remove("background_uri").putString("background_kind", "none").apply()
                                }
                            }
                            Text("Desenfoque del fondo", color = SoftWhite, fontSize = 11.sp)
                            Slider(value = blurAmount, onValueChange = { blurAmount = it }, valueRange = 0f..28f, onValueChangeFinished = { preferences.edit().putFloat("blur_amount", blurAmount).apply() })
                            Text("Oscuridad del fondo", color = SoftWhite, fontSize = 11.sp)
                            Slider(value = darkness, onValueChange = { darkness = it }, valueRange = 0.05f..0.8f, onValueChangeFinished = { preferences.edit().putFloat("darkness", darkness).apply() })
                            Text("El vídeo se reproduce sin sonido y en bucle.", color = Muted, fontSize = 10.sp)
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                HeroCard(currentSong, playing) {
                    val active = player
                    if (active == null) songs.firstOrNull()?.let { startSong(it) }
                    else if (playing) { active.pause(); playing = false }
                    else { active.start(); playing = true }
                }
                Spacer(Modifier.height(19.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("TU COLECCIÓN", color = SoftWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Spacer(Modifier.weight(1f))
                    Text("${songs.size} pistas", color = Muted, fontSize = 11.sp)
                }
                Spacer(Modifier.height(11.dp))
                GlassSearch(search, { search = it })
                Spacer(Modifier.height(11.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    listOf("Todo", "Favoritos").forEach { tab -> TabPill(tab, selectedTab == tab) { selectedTab = tab } }
                }
                Spacer(Modifier.height(11.dp))

                if (!permissionGranted) {
                    GlassSurface(Modifier.fillMaxWidth()) {
                        Column {
                            Text("Tu música te espera", color = SoftWhite, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(6.dp))
                            Text("Permite el acceso al audio para llenar YUUKI SONG con tus canciones.", color = Muted, fontSize = 13.sp)
                            Spacer(Modifier.height(13.dp))
                            AccentButton("DAR PERMISO", onClick = { permissionLauncher.launch(permissionName) })
                        }
                    }
                } else if (visibleSongs.isEmpty()) {
                    GlassSurface(Modifier.fillMaxWidth()) {
                        Column {
                            Text(if (selectedTab == "Favoritos") "Aún no tienes favoritos" else "Tu biblioteca está esperando", color = SoftWhite, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(5.dp))
                            Text(
                                if (selectedTab == "Favoritos") "Toca el corazón de una canción para guardarla aquí."
                                else if (search.isNotBlank()) "No encontramos coincidencias. Prueba otra búsqueda."
                                else "No encontramos archivos de música en el dispositivo.",
                                color = Muted, fontSize = 13.sp
                            )
                        }
                    }
                } else {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        items(visibleSongs, key = { it.id }) { song ->
                            SongTile(song, currentSong?.id == song.id, song.id in favorites,
                                onClick = { startSong(song) },
                                onFavorite = { if (song.id in favorites) favorites.remove(song.id) else favorites.add(song.id) })
                        }
                    }
                }
                if (currentSong != null) {
                    Spacer(Modifier.height(11.dp))
                    MiniPlayer(currentSong!!, playing,
                        onPlayPause = {
                            val active = player
                            if (active == null) currentSong?.let { startSong(it) }
                            else if (playing) { active.pause(); playing = false }
                            else { active.start(); playing = true }
                        },
                        onNext = {
                            val index = songs.indexOfFirst { it.id == currentSong?.id }
                            if (songs.isNotEmpty()) startSong(songs[(index + 1).mod(songs.size)])
                        })
                }
            }
        }
    }
}

@Composable
private fun Header(onSettingsClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).shadow(20.dp, RoundedCornerShape(17.dp), ambientColor = Lavender.copy(alpha = 0.55f)).clip(RoundedCornerShape(17.dp)).background(Brush.linearGradient(listOf(Color(0xFFF0E9FF), Color(0xFF8CEBF4), Color(0xFF9C82FF)))), contentAlignment = Alignment.Center) {
            Text("Y", color = Color(0xFF17132F), fontSize = 26.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text("YUUKI SONG", color = SoftWhite, fontSize = 20.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
            Text("MUSIC IN A NEW LIGHT", color = Muted, fontSize = 8.sp, letterSpacing = 2.1.sp)
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.10f)).border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape).clickable(onClick = onSettingsClick).padding(horizontal = 11.dp, vertical = 8.dp)) {
            Text("⚙ AJUSTES", color = Aqua, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
    }
}

@Composable
private fun HeroCard(song: Song?, playing: Boolean, onPlay: () -> Unit) {
    GlassSurface(Modifier.fillMaxWidth(), radius = 30.dp, padding = 17.dp) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("EXPERIENCIA SONORA", color = Aqua, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                Spacer(Modifier.weight(1f))
                Text("✧  LIVE GLASS", color = Lavender, fontSize = 9.sp)
            }
            Spacer(Modifier.height(15.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(112.dp).shadow(22.dp, RoundedCornerShape(25.dp), ambientColor = Lavender.copy(alpha = 0.55f)).clip(RoundedCornerShape(25.dp)).background(Brush.linearGradient(listOf(Color(0xFFE0D5FF), Color(0xFF7864D7), Color(0xFF36C8D9)))), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(78.dp).clip(CircleShape).background(Color(0xFF17152F).copy(alpha = 0.92f)).border(1.dp, Color.White.copy(alpha = 0.38f), CircleShape), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(17.dp).clip(CircleShape).background(Color(0xFFE8E3FF)))
                        Text("♫", color = Color.Transparent, fontSize = 1.sp)
                    }
                    Box(Modifier.align(Alignment.TopStart).fillMaxWidth().height(34.dp).background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.34f), Color.Transparent))))
                }
                Spacer(Modifier.width(15.dp))
                Column(Modifier.weight(1f)) {
                    Text("AHORA SUENA", color = Lavender, fontSize = 9.sp, letterSpacing = 1.7.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(7.dp))
                    Text(song?.title ?: "Tu mundo, tu música", color = SoftWhite, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Text(song?.artist ?: "Descubre tu biblioteca", color = Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(11.dp))
                    AccentButton(if (playing) "PAUSAR Ⅱ" else "REPRODUCIR ▶", onPlay, compact = true)
                }
            }
            Spacer(Modifier.height(17.dp))
            Equalizer(playing)
        }
    }
}

@Composable
private fun Equalizer(playing: Boolean) {
    val heights = listOf(8, 15, 11, 23, 14, 29, 12, 20, 9, 25, 14, 19, 8, 15, 11, 24, 9, 17, 12, 22, 8, 14, 10, 19)
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
        heights.forEachIndexed { index, height ->
            val transition = rememberInfiniteTransition(label = "eq$index")
            val scale by transition.animateFloat(if (playing) 0.35f else 0.48f, if (playing) 1f else 0.70f,
                infiniteRepeatable(tween(if (playing) 380 + index * 31 else 1100 + index * 20, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bar$index")
            Box(Modifier.weight(1f).height((height * scale).dp).clip(RoundedCornerShape(5.dp)).background(Brush.verticalGradient(listOf(Aqua, Lavender.copy(alpha = 0.65f)))))
        }
    }
}

@Composable
private fun GlassSearch(value: String, onValueChange: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.085f)).border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("⌕", color = Aqua, fontSize = 22.sp)
        Spacer(Modifier.width(9.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("Buscar canciones o artistas...", color = Color(0xFFA9A3C3), fontSize = 12.sp)
            BasicTextField(value, onValueChange, singleLine = true, textStyle = TextStyle(color = SoftWhite, fontSize = 13.sp), modifier = Modifier.fillMaxWidth())
        }
        if (value.isNotEmpty()) Text("×", color = Muted, fontSize = 19.sp, modifier = Modifier.clickable { onValueChange("") })
    }
}

@Composable
private fun TabPill(text: String, selected: Boolean, onClick: () -> Unit) {
    val tint by animateColorAsState(if (selected) Color(0xFF9D8AFF).copy(alpha = 0.34f) else Color.White.copy(alpha = 0.075f), label = "tab")
    Box(Modifier.clip(CircleShape).background(tint).border(1.dp, Color.White.copy(alpha = if (selected) 0.25f else 0.10f), CircleShape).clickable(onClick = onClick).padding(horizontal = 17.dp, vertical = 9.dp)) {
        Text(text, color = if (selected) SoftWhite else Muted, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun SongTile(song: Song, isCurrent: Boolean, isFavorite: Boolean, onClick: () -> Unit, onFavorite: () -> Unit) {
    val tint by animateColorAsState(if (isCurrent) Color(0xFF9B88FF).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.065f), label = "song-tint")
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).background(tint).border(1.dp, Color.White.copy(alpha = if (isCurrent) 0.23f else 0.10f), RoundedCornerShape(19.dp)).clickable(onClick = onClick).padding(horizontal = 11.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(43.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(Color(0xFF9C8BDF), Color(0xFF347D91)))), contentAlignment = Alignment.Center) { Text("♫", color = Color.White, fontSize = 21.sp) }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, color = SoftWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(song.artist, color = Muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(if (isFavorite) "♥" else "♡", color = if (isFavorite) Color(0xFFFFA5D0) else Muted, fontSize = 21.sp, modifier = Modifier.clickable(onClick = onFavorite).padding(horizontal = 8.dp, vertical = 5.dp))
        Text(if (isCurrent) "♫" else "···", color = Aqua, fontSize = 14.sp)
    }
}

@Composable
private fun MiniPlayer(song: Song, playing: Boolean, onPlayPause: () -> Unit, onNext: () -> Unit) {
    GlassSurface(Modifier.fillMaxWidth(), radius = 23.dp, padding = 11.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(Brush.linearGradient(listOf(Lavender, Aqua))), contentAlignment = Alignment.Center) { Text("♫", color = Ink, fontSize = 22.sp) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, color = SoftWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artist, color = Muted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            PlayerControl(if (playing) "Ⅱ" else "▶", onPlayPause)
            Spacer(Modifier.width(7.dp))
            PlayerControl("»", onNext)
        }
    }
}

@Composable
private fun PlayerControl(label: String, onClick: () -> Unit) {
    Box(Modifier.size(37.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.13f)).border(1.dp, Color.White.copy(alpha = 0.20f), CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = SoftWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AccentButton(text: String, onClick: () -> Unit, compact: Boolean = false) {
    Box(Modifier.shadow(if (compact) 9.dp else 15.dp, CircleShape, ambientColor = Lavender.copy(alpha = 0.45f)).clip(CircleShape).background(Brush.horizontalGradient(listOf(Color(0xFFE0D5FF), Color(0xFF8BEAF4)))).clickable(onClick = onClick).padding(horizontal = if (compact) 14.dp else 19.dp, vertical = if (compact) 8.dp else 11.dp), contentAlignment = Alignment.Center) {
        Text(text, color = Color(0xFF17132D), fontSize = if (compact) 9.sp else 11.sp, fontWeight = FontWeight.Black, letterSpacing = 0.45.sp)
    }
}

@Composable
private fun GlassSurface(modifier: Modifier = Modifier, radius: Dp = 24.dp, padding: Dp = 15.dp, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(radius)
    Box(
        modifier
            .shadow(28.dp, shape, ambientColor = Color(0xFF8872FF).copy(alpha = 0.30f), spotColor = Color(0xFF58DCEB).copy(alpha = 0.16f))
            .clip(shape)
            // Capas de cristal: tinte frío, profundidad inferior y reflejo superior.
            .background(Color(0xFF17213D).copy(alpha = 0.30f))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.205f),
                        Color(0xFFB6A6FF).copy(alpha = 0.105f),
                        Color(0xFF75E8F2).copy(alpha = 0.085f),
                        Color(0xFF11152D).copy(alpha = 0.16f)
                    )
                )
            )
            .border(
                width = 1.15.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.66f),
                        Color(0xFFBBAEFF).copy(alpha = 0.34f),
                        Color(0xFF82F0F4).copy(alpha = 0.38f),
                        Color.White.copy(alpha = 0.14f)
                    )
                ),
                shape = shape
            )
            .padding(padding)
    ) {
        // Brillo especular suave en la parte superior del cristal.
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.145f),
                        0.18f to Color.White.copy(alpha = 0.055f),
                        0.52f to Color.Transparent,
                        1.0f to Color(0xFF070A20).copy(alpha = 0.12f)
                    )
                )
        )
        // Reflejo diagonal violeta/turquesa, como una lámina de vidrio pulido.
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.075f),
                            Color.Transparent,
                            Color(0xFF8BEAF4).copy(alpha = 0.045f),
                            Color.Transparent
                        )
                    )
                )
        )
        // Línea de luz interior que da sensación de grosor al borde.
        Box(
            Modifier
                .matchParentSize()
                .padding(1.dp)
                .clip(RoundedCornerShape((radius - 1.dp).coerceAtLeast(0.dp)))
                .border(0.65.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape((radius - 1.dp).coerceAtLeast(0.dp)))
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.72f), Color(0xFF9DEFF5).copy(alpha = 0.42f), Color.Transparent))))
        content()
    }
}
