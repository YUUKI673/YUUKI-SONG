package com.yuuki.song

import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

private data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val uri: Uri
)

private val Ink = Color(0xFF09091B)
private val Lavender = Color(0xFFBBA8FF)
private val Aqua = Color(0xFF82E8F5)
private val SoftWhite = Color(0xFFF8F6FF)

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
    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                else Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var currentSong by remember { mutableStateOf<Song?>(null) }
    var playing by remember { mutableStateOf(false) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var search by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf("Todo") }

    val permission = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else Manifest.permission.READ_EXTERNAL_STORAGE

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { permissionGranted = it }

    fun scanLibrary() {
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST
        )
        val result = mutableListOf<Song>()
        context.contentResolver.query(
            collection,
            projection,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                result += Song(
                    id,
                    cursor.getString(titleCol) ?: "Canción sin título",
                    cursor.getString(artistCol)?.takeUnless { it == "<unknown>" } ?: "Artista desconocido",
                    ContentUris.withAppendedId(collection, id)
                )
            }
        }
        songs.clear()
        songs.addAll(result)
    }

    fun releasePlayer() {
        val old = player
        if (old != null) {
            try {
                if (old.isPlaying) old.pause()
                old.stop()
            } catch (_: IllegalStateException) {
                // Ya estaba detenido.
            } finally {
                old.release()
            }
        }
        player = null
        playing = false
    }

    fun startSong(song: Song) {
        releasePlayer()
        val created = runCatching { MediaPlayer.create(context, song.uri) }.getOrNull()
        currentSong = song
        if (created == null) {
            playing = false
            return
        }
        player = created
        created.setOnCompletionListener {
            playing = false
        }
        created.start()
        playing = true
    }

    LaunchedEffect(permissionGranted) {
        if (permissionGranted) scanLibrary()
    }
    DisposableEffect(Unit) {
        onDispose { releasePlayer() }
    }

    val visibleSongs = songs.filter { song ->
        val matchesSearch = song.title.contains(search, true) || song.artist.contains(search, true)
        val matchesTab = selectedTab == "Todo" || song.id in favorites
        matchesSearch && matchesTab
    }

    val transition = rememberInfiniteTransition(label = "ambient")
    val glowAlpha by transition.animateFloat(
        initialValue = 0.20f,
        targetValue = 0.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow"
    )
    val drift by transition.animateFloat(
        initialValue = -12f,
        targetValue = 18f,
        animationSpec = infiniteRepeatable(
            animation = tween(5200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "drift"
    )

    Surface(modifier = Modifier.fillMaxSize(), color = Ink) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF08091B), Color(0xFF17102F), Color(0xFF071C31))
                    )
                )
        ) {
            Box(
                Modifier
                    .offset(x = 175.dp + drift.dp, y = 80.dp)
                    .size(230.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF7558FF).copy(alpha = glowAlpha))
            )
            Box(
                Modifier
                    .offset(x = (-95).dp, y = 360.dp - drift.dp)
                    .size(210.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF20CDE2).copy(alpha = glowAlpha * 0.55f))
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 38.dp, start = 20.dp, end = 20.dp, bottom = 14.dp)
            ) {
                Header()
                Spacer(Modifier.height(22.dp))
                HeroCard(
                    song = currentSong,
                    playing = playing,
                    onPlay = {
                        if (currentSong != null && player != null) {
                            val active = player
                            if (playing) {
                                active?.pause()
                                playing = false
                            } else {
                                active?.start()
                                playing = true
                            }
                        } else if (songs.isNotEmpty()) startSong(songs.first())
                    }
                )
                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "TU COLECCIÓN",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${songs.size} pistas",
                        color = Color(0xFFB9B3D2),
                        fontSize = 12.sp
                    )
                }
                Spacer(Modifier.height(12.dp))
                GlassSearch(value = search, onValueChange = { search = it })
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    listOf("Todo", "Favoritos").forEach { tab ->
                        TabPill(
                            text = tab,
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))

                if (!permissionGranted) {
                    GlassSurface(Modifier.fillMaxWidth(), radius = 22.dp) {
                        Column {
                            Text("Tu música te espera", color = SoftWhite, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(6.dp))
                            Text("Permite el acceso al audio para llenar YUUKI SONG con tus canciones.", color = Color(0xFFC9C4DF), fontSize = 13.sp)
                            Spacer(Modifier.height(14.dp))
                            AccentButton("Dar permiso", onClick = { permissionLauncher.launch(permission) })
                        }
                    }
                } else if (visibleSongs.isEmpty()) {
                    GlassSurface(Modifier.fillMaxWidth(), radius = 22.dp) {
                        Column {
                            Text(
                                if (selectedTab == "Favoritos") "Aún no tienes favoritos" else "Tu biblioteca está esperando",
                                color = SoftWhite,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                if (selectedTab == "Favoritos") "Toca el corazón de una canción para guardarla aquí."
                                else if (search.isNotBlank()) "No encontramos coincidencias. Prueba otra búsqueda."
                                else "No encontramos archivos de música en el dispositivo.",
                                color = Color(0xFFC9C4DF),
                                fontSize = 13.sp
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        items(visibleSongs, key = { it.id }) { song ->
                            SongTile(
                                song = song,
                                isCurrent = currentSong?.id == song.id,
                                isFavorite = song.id in favorites,
                                onClick = { startSong(song) },
                                onFavorite = {
                                    if (song.id in favorites) favorites.remove(song.id)
                                    else favorites.add(song.id)
                                }
                            )
                        }
                    }
                }

                if (currentSong != null) {
                    Spacer(Modifier.height(12.dp))
                    MiniPlayer(
                        song = currentSong!!,
                        playing = playing,
                        onPlayPause = {
                            val active = player
                            if (active != null) {
                                if (playing) {
                                    active.pause()
                                    playing = false
                                } else {
                                    active.start()
                                    playing = true
                                }
                            } else currentSong?.let { startSong(it) }
                        },
                        onNext = {
                            val index = songs.indexOfFirst { it.id == currentSong?.id }
                            if (songs.isNotEmpty()) startSong(songs[(index + 1).mod(songs.size)])
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun Header() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(49.dp)
                .shadow(18.dp, RoundedCornerShape(17.dp), ambientColor = Lavender.copy(alpha = 0.45f))
                .clip(RoundedCornerShape(17.dp))
                .background(Brush.linearGradient(listOf(Color(0xFFE2D8FF), Color(0xFF70E8F5)))),
            contentAlignment = Alignment.Center
        ) {
            Text("Y", color = Color(0xFF19132F), fontSize = 25.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text("YUUKI SONG", color = SoftWhite, fontSize = 21.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
            Text("MUSIC IN A NEW LIGHT", color = Color(0xFFBDB6D9), fontSize = 9.sp, letterSpacing = 2.1.sp)
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.09f))
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Text("✦  GLASS", color = Aqua, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
    }
}

@Composable
private fun HeroCard(song: Song?, playing: Boolean, onPlay: () -> Unit) {
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        radius = 30.dp,
        padding = 18.dp
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("EXPERIENCIA SONORA", color = Aqua, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Spacer(Modifier.weight(1f))
                Text("✧  01", color = Color(0xFFBFB4F4), fontSize = 11.sp)
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .shadow(20.dp, RoundedCornerShape(25.dp), ambientColor = Color(0xFF8C6DFF).copy(alpha = 0.5f))
                        .clip(RoundedCornerShape(25.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFFB7A4FF), Color(0xFF6A55C9), Color(0xFF4AD5E5))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF15142E).copy(alpha = 0.82f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("♫", color = Color(0xFFD9D0FF), fontSize = 43.sp)
                    }
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(11.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.9f))
                    )
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("AHORA SUENA", color = Color(0xFFC7BFF0), fontSize = 9.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(7.dp))
                    Text(
                        song?.title ?: "Tu mundo, tu música",
                        color = SoftWhite,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        song?.artist ?: "Descubre tu biblioteca",
                        color = Color(0xFFC5C0D9),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(12.dp))
                    AccentButton(if (playing) "PAUSAR Ⅱ" else "REPRODUCIR ▶", onClick = onPlay, compact = true)
                }
            }
            Spacer(Modifier.height(17.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
                val heights = listOf(8, 16, 11, 23, 14, 29, 12, 20, 9, 25, 14, 19, 8, 15, 11, 24, 9, 17, 12, 22, 8, 14, 10, 19)
                heights.forEachIndexed { index, height ->
                    val transition = rememberInfiniteTransition(label = "equalizer$index")
                    val scale by transition.animateFloat(
                        initialValue = 0.45f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(500 + index * 37, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "bar$index"
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .height((height * scale).dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(Aqua.copy(alpha = 0.9f), Lavender.copy(alpha = 0.65f))
                                )
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassSearch(value: String, onValueChange: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(17.dp))
            .background(Color.White.copy(alpha = 0.075f))
            .padding(horizontal = 15.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("⌕", color = Aqua, fontSize = 22.sp)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("Buscar canciones o artistas...", color = Color(0xFF9F9AB9), fontSize = 13.sp)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = SoftWhite, fontSize = 13.sp),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) Text("×", color = Color(0xFFCAC3E8), fontSize = 18.sp, modifier = Modifier.clickable { onValueChange("") })
    }
}

@Composable
private fun TabPill(text: String, selected: Boolean, onClick: () -> Unit) {
    val color by animateColorAsState(
        if (selected) Color(0xFF9E8BFF).copy(alpha = 0.30f) else Color.White.copy(alpha = 0.07f),
        label = "tabColor"
    )
    Box(
        Modifier
            .clip(CircleShape)
            .background(color)
            .clickable(onClick = onClick)
            .padding(horizontal = 17.dp, vertical = 9.dp)
    ) {
        Text(text, color = if (selected) SoftWhite else Color(0xFFB8B2D0), fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun SongTile(
    song: Song,
    isCurrent: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onFavorite: () -> Unit
) {
    val tint by animateColorAsState(
        if (isCurrent) Color(0xFF8B79E8).copy(alpha = 0.24f) else Color.White.copy(alpha = 0.065f),
        label = "tileTint"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(19.dp))
            .background(tint)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(43.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF7564B8), Color(0xFF286B82)))),
            contentAlignment = Alignment.Center
        ) {
            Text("♫", color = Color.White, fontSize = 21.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, color = SoftWhite, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(song.artist, color = Color(0xFFB7B1CE), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            if (isFavorite) "♥" else "♡",
            color = if (isFavorite) Color(0xFFFF9FCB) else Color(0xFFBDB6D9),
            fontSize = 21.sp,
            modifier = Modifier
                .clickable(onClick = onFavorite)
                .padding(horizontal = 8.dp, vertical = 5.dp)
        )
        Text(if (isCurrent) "♫" else "•••", color = Aqua, fontSize = 14.sp)
    }
}

@Composable
private fun MiniPlayer(
    song: Song,
    playing: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit
) {
    GlassSurface(Modifier.fillMaxWidth(), radius = 22.dp, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Brush.linearGradient(listOf(Lavender, Aqua))),
                contentAlignment = Alignment.Center
            ) { Text("♫", color = Ink, fontSize = 22.sp) }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, color = SoftWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artist, color = Color(0xFFB9B3D0), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            PlayerControl(if (playing) "Ⅱ" else "▶", onPlayPause)
            Spacer(Modifier.width(7.dp))
            PlayerControl("»", onNext)
        }
    }
}

@Composable
private fun PlayerControl(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(37.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = SoftWhite, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AccentButton(text: String, onClick: () -> Unit, compact: Boolean = false) {
    Box(
        Modifier
            .shadow(if (compact) 8.dp else 14.dp, CircleShape, ambientColor = Lavender.copy(alpha = 0.4f))
            .clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(Color(0xFFC7B5FF), Color(0xFF7CE5F0))))
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 14.dp else 19.dp, vertical = if (compact) 8.dp else 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color(0xFF17132D), fontSize = if (compact) 9.sp else 12.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
    }
}

@Composable
private fun GlassSurface(
    modifier: Modifier = Modifier,
    radius: androidx.compose.ui.unit.Dp = 24.dp,
    padding: androidx.compose.ui.unit.Dp = 16.dp,
    content: @Composable () -> Unit
) {
    Box(
        modifier
            .shadow(22.dp, RoundedCornerShape(radius), ambientColor = Color(0xFF8872FF).copy(alpha = 0.16f))
            .clip(RoundedCornerShape(radius))
            .background(Color.White.copy(alpha = 0.075f))
            .background(
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.105f),
                        Color(0xFF9B8CFF).copy(alpha = 0.045f),
                        Color(0xFF72E8F2).copy(alpha = 0.035f),
                        Color.White.copy(alpha = 0.025f)
                    )
                )
            )
            .padding(padding)
    ) {
        content()
    }
}
