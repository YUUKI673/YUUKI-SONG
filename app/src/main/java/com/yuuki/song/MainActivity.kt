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
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                YuukiSongApp()
            }
        }
    }
}

@Composable
private fun YuukiSongApp() {
    val context = LocalContext.current
    val songs = remember { mutableStateListOf<Song>() }
    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                else Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var currentIndex by remember { mutableStateOf(-1) }
    var isPlaying by remember { mutableStateOf(false) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var searchText by remember { mutableStateOf("") }

    val permissionName = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionGranted = granted
    }

    fun loadSongs() {
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        val found = mutableListOf<Song>()
        context.contentResolver.query(
            collection,
            projection,
            selection,
            null,
            sortOrder
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val title = cursor.getString(titleColumn) ?: "Canción desconocida"
                val artist = cursor.getString(artistColumn)
                    ?.takeUnless { it == "<unknown>" }
                    ?: "Artista desconocido"
                val contentUri = ContentUris.withAppendedId(collection, id)
                found.add(Song(id, title, artist, contentUri))
            }
        }
        songs.clear()
        songs.addAll(found)
    }

    fun stopAndRelease() {
        val oldPlayer = player
        if (oldPlayer != null) {
            try {
                if (oldPlayer.isPlaying) oldPlayer.pause()
                oldPlayer.stop()
            } catch (_: IllegalStateException) {
                // El reproductor puede haberse detenido antes.
            } finally {
                oldPlayer.release()
            }
        }
        player = null
        isPlaying = false
    }

    fun playSong(index: Int) {
        if (index !in songs.indices) return
        stopAndRelease()
        currentIndex = index
        val newPlayer = runCatching {
            MediaPlayer.create(context, songs[index].uri)
        }.getOrNull()

        if (newPlayer == null) {
            isPlaying = false
            return
        }

        player = newPlayer
        newPlayer.setOnCompletionListener {
            isPlaying = false
            currentIndex = -1
            stopAndRelease()
        }
        newPlayer.start()
        isPlaying = true
    }

    LaunchedEffect(permissionGranted) {
        if (permissionGranted) loadSongs()
    }

    DisposableEffect(Unit) {
        onDispose { stopAndRelease() }
    }

    val filteredSongs = songs.filter {
        it.title.contains(searchText, ignoreCase = true) ||
            it.artist.contains(searchText, ignoreCase = true)
    }

    val background = Brush.linearGradient(
        colors = listOf(
            Color(0xFF090B20),
            Color(0xFF17113B),
            Color(0xFF071D35)
        )
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF090B20)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(background)
                .padding(horizontal = 18.dp, vertical = 22.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFFB9A5FF), Color(0xFF54D9FF))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("♫", color = Color(0xFF11132D), fontSize = 29.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "YUUKI SONG",
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Tu música, tu universo",
                            color = Color(0xFFB9B6D8),
                            fontSize = 12.sp
                        )
                    }
                }

                Spacer(Modifier.height(26.dp))

                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Text(
                            "TU BIBLIOTECA",
                            color = Color(0xFFBDB8E9),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp
                        )
                        Spacer(Modifier.height(7.dp))
                        Text(
                            "${songs.size} canciones encontradas",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(14.dp))
                        if (!permissionGranted) {
                            Text(
                                "Permite el acceso al audio para encontrar la música guardada en tu teléfono.",
                                color = Color(0xFFE1DDFB),
                                fontSize = 14.sp
                            )
                            Spacer(Modifier.height(12.dp))
                            GlassButton(
                                text = "Permitir acceso",
                                onClick = { permissionLauncher.launch(permissionName) }
                            )
                        } else {
                            GlassSearchField(
                                value = searchText,
                                onValueChange = { searchText = it }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                Text(
                    "TODAS LAS CANCIONES",
                    color = Color(0xFFD5D1F4),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                )
                Spacer(Modifier.height(10.dp))

                if (permissionGranted && songs.isEmpty()) {
                    GlassPanel(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Todavía no encontramos canciones. Comprueba que tengas archivos de música guardados en el teléfono.",
                            color = Color(0xFFE1DDFB),
                            fontSize = 14.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        itemsIndexed(filteredSongs, key = { _, song -> song.id }) { _, song ->
                            val originalIndex = songs.indexOfFirst { it.id == song.id }
                            val selected = currentIndex == originalIndex
                            SongRow(
                                song = song,
                                selected = selected,
                                onClick = { playSong(originalIndex) }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (currentIndex in songs.indices) songs[currentIndex].title
                                else "Nada se está reproduciendo",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (currentIndex in songs.indices) songs[currentIndex].artist
                                else "Elige una canción de tu biblioteca",
                                color = Color(0xFFBDB8D8),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        GlassButton(
                            text = if (isPlaying) "Ⅱ" else "▶",
                            onClick = {
                                val activePlayer = player
                                if (activePlayer != null && currentIndex in songs.indices) {
                                    if (isPlaying) {
                                        activePlayer.pause()
                                        isPlaying = false
                                    } else {
                                        activePlayer.start()
                                        isPlaying = true
                                    }
                                } else if (songs.isNotEmpty()) {
                                    playSong(0)
                                }
                            },
                            compact = true
                        )
                        Spacer(Modifier.width(8.dp))
                        GlassButton(
                            text = "»",
                            onClick = {
                                if (songs.isNotEmpty()) {
                                    val next = if (currentIndex + 1 in songs.indices) currentIndex + 1 else 0
                                    playSong(next)
                                }
                            },
                            compact = true
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassPanel(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(25.dp))
            .background(Color.White.copy(alpha = 0.09f))
            .background(
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.10f),
                        Color(0xFF9B8CFF).copy(alpha = 0.045f),
                        Color.White.copy(alpha = 0.025f)
                    )
                )
            )
            .padding(16.dp)
    ) {
        content()
    }
}

@Composable
private fun GlassButton(
    text: String,
    onClick: () -> Unit,
    compact: Boolean = false
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.15f))
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 16.dp else 20.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = Color.White,
            fontSize = if (compact) 20.sp else 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun GlassSearchField(
    value: String,
    onValueChange: (String) -> Unit
) {
    androidx.compose.material3.OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text("Buscar canción o artista", color = Color(0xFFBDB8D8)) },
        shape = RoundedCornerShape(18.dp),
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = Color(0xFF9E8CFF),
            unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
            cursorColor = Color(0xFFB9A5FF),
            focusedContainerColor = Color.White.copy(alpha = 0.07f),
            unfocusedContainerColor = Color.White.copy(alpha = 0.05f)
        )
    )
}

@Composable
private fun SongRow(
    song: Song,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tint by animateColorAsState(
        targetValue = if (selected) Color(0xFF8C7BFF).copy(alpha = 0.28f)
        else Color.White.copy(alpha = 0.075f),
        label = "songRowTint"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(tint)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Color.White.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Text("♫", color = Color(0xFFB9A5FF), fontSize = 22.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                song.title,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                song.artist,
                color = Color(0xFFBDB8D8),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selected) {
            Text("♫", color = Color(0xFFB9A5FF), fontSize = 20.sp)
        }
    }
}
