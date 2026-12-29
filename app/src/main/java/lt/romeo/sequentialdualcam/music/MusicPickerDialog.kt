package lt.romeo.sequentialdualcam.music

import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import lt.romeo.sequentialdualcam.MusicLevel

@Composable
fun MusicPickerDialog(
    onDismiss: () -> Unit,
    onSelect: (MusicTrack?, Long) -> Unit,
    musicLevel: MusicLevel,
    onMusicLevelChange: (MusicLevel) -> Unit,
    selectedMusic: MusicTrack? = null,
    selectedMusicOffsetMs: Long = 0L
) {
    val context = LocalContext.current
    var tracks by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var searchInput by remember { mutableStateOf("") }
    var submittedQuery by remember { mutableStateOf("instrumental") }
    var retryTick by remember { mutableIntStateOf(0) }
    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var previewTrackId by remember { mutableStateOf<Long?>(null) }
    var offsetTrack by remember { mutableStateOf(selectedMusic) }
    var offsetMs by remember { mutableLongStateOf(selectedMusicOffsetMs) }
    var hasLoadedOnce by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(offsetTrack?.id) {
        if (offsetTrack != null) {
            listState.scrollToItem(0)
        }
    }

    fun stopPreview() {
        runCatching { previewPlayer?.stop() }
        previewPlayer?.release()
        previewPlayer = null
        previewTrackId = null
    }

    LaunchedEffect(submittedQuery, retryTick) {
        if (hasLoadedOnce) {
            offsetTrack = null
            offsetMs = 0L
        } else {
            hasLoadedOnce = true
        }
        isLoading = true
        loadError = null
        try {
            tracks = MusicLibrary.searchTracks(submittedQuery, randomize = true)
        } catch (e: Exception) {
            android.util.Log.e("MusicLibrary", "search failed", e)
            tracks = emptyList()
            loadError = "Nepavyko įkelti takelių. Patikrinkite interneto ryšį."
        }
        isLoading = false
    }

    DisposableEffect(Unit) {
        onDispose {
            previewPlayer?.release()
        }
    }

    Dialog(
        onDismissRequest = {
            stopPreview()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 20.dp, bottomEnd = 20.dp),
            color = Color(0xFF17171E)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 10.dp)
                        .size(width = 40.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.18f))
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFFFF3B5C), Color(0xFFFF7A18))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.MusicNote,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Muzika",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1
                        )
                        Text(
                            tracks.firstOrNull()?.source?.takeIf { it.isNotBlank() }?.let { "Šaltinis: $it" }
                                ?: "Šaltinis: FreeToUse + Archive.org",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9CA0AE),
                            maxLines = 1
                        )
                    }
                    IconButton(onClick = {
                        stopPreview()
                        onDismiss()
                    }) {
                        Icon(Icons.Filled.Close, contentDescription = "Uždaryti", tint = Color.White)
                    }
                }

                OutlinedTextField(
                    value = searchInput,
                    onValueChange = { searchInput = it },
                    placeholder = { Text("Ieškoti takelių...", color = Color(0xFF9CA0AE)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = Color(0xFF9CA0AE)) },
                    trailingIcon = {
                        IconButton(onClick = { submittedQuery = searchInput.trim() }) {
                            Icon(Icons.Filled.Search, contentDescription = "Ieškoti", tint = Color.White)
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { submittedQuery = searchInput.trim() }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFF23232E),
                        unfocusedContainerColor = Color(0xFF23232E),
                        focusedBorderColor = Color(0xFFFF3B5C),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.08f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = Color(0xFFFF3B5C)
                    )
                )

                Spacer(Modifier.height(6.dp))

                val sliderTrack = offsetTrack
                if (sliderTrack != null && sliderTrack.duration > 0) {
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF23232E))
                            .border(
                                1.dp,
                                Color.White.copy(alpha = 0.08f),
                                RoundedCornerShape(14.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                sliderTrack.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                formatDuration((offsetMs / 1000).toInt()),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFF7A18)
                            )
                        }
                        Text(
                            "Fragmento pradžia",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9CA0AE)
                        )
                        Slider(
                            value = (offsetMs / 1000f).coerceIn(0f, sliderTrack.duration.toFloat()),
                            onValueChange = { sec ->
                                offsetMs = (sec * 1000f).toLong()
                                runCatching { previewPlayer?.seekTo(offsetMs.toInt()) }
                            },
                            valueRange = 0f..sliderTrack.duration.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color(0xFFFF3B5C),
                                inactiveTrackColor = Color.White.copy(alpha = 0.15f)
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Muzika",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.35f))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MusicLevel.entries.forEach { level ->
                            val selected = musicLevel == level
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .then(if (selected) Modifier.background(Color.White) else Modifier)
                                    .clickable {
                                        onMusicLevelChange(level)
                                        runCatching {
                                            previewPlayer?.setVolume(level.previewGain, level.previewGain)
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    level.labelLt,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.Black else Color(0xFF9CA0AE),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                    loadError != null -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    loadError!!,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Button(onClick = { retryTick++ }) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Bandykite dar kartą")
                                }
                            }
                        }
                    }
                    tracks.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Takelių nerasta. Pabandykite kitą paiešką.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    else -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF23232E))
                                .border(
                                    1.dp,
                                    Color.White.copy(alpha = 0.08f),
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    stopPreview()
                                    onSelect(null, 0L)
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = null, tint = Color(0xFF9CA0AE))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Be muzikos",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        val displayTracks = if (offsetTrack != null) {
                            val current = tracks.firstOrNull { it.id == offsetTrack?.id }
                                ?: offsetTrack!!
                            listOf(current) + tracks.filter { it.id != current.id }
                        } else {
                            tracks
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            items(displayTracks, key = { it.id }) { track ->
                                val isCurrent = offsetTrack != null && track.id == offsetTrack?.id
                                MusicTrackItem(
                                    track = track,
                                    isCurrent = isCurrent,
                                    dimmed = offsetTrack != null && !isCurrent,
                                    isPreviewing = previewTrackId == track.id,
                                    onPreview = {
                                        if (track.audioUrl.isBlank()) return@MusicTrackItem
                                        if (offsetTrack?.id != track.id) {
                                            offsetMs = 0L
                                        }
                                        offsetTrack = track
                                        stopPreview()
                                        previewPlayer = try {
                                            MediaPlayer().apply {
                                                setDataSource(context, android.net.Uri.parse(track.audioUrl))
                                                prepareAsync()
                                                setOnPreparedListener { mp ->
                                                    val d = mp.duration / 1000
                                                    if (d > 0) {
                                                        val updated = track.copy(duration = d)
                                                        offsetTrack = updated
                                                        tracks = tracks.map {
                                                            if (it.id == track.id) updated else it
                                                        }
                                                    }
                                                    if (offsetMs > 0) mp.seekTo(offsetMs.toInt())
                                                    mp.setVolume(musicLevel.previewGain, musicLevel.previewGain)
                                                    mp.start()
                                                }
                                                setOnCompletionListener {
                                                    previewTrackId = null
                                                }
                                                setOnErrorListener { _, _, _ ->
                                                    previewTrackId = null
                                                    true
                                                }
                                            }
                                        } catch (e: Exception) {
                                            null
                                        }
                                        previewTrackId = track.id
                                    },
                                    onStopPreview = { stopPreview() },
                                    onSelect = {
                                        val off = if (offsetTrack?.id == track.id) offsetMs else 0L
                                        stopPreview()
                                        onSelect(track, off)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

}

@Composable
private fun MusicTrackItem(
    track: MusicTrack,
    isCurrent: Boolean = false,
    dimmed: Boolean = false,
    isPreviewing: Boolean,
    onPreview: () -> Unit,
    onStopPreview: () -> Unit,
    onSelect: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .alpha(if (dimmed) 0.45f else 1f)
            .clickable { if (dimmed) onPreview() else onSelect() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrent) Color(0xFF2B1E26) else Color(0xFF23232E)
        ),
        border = if (isCurrent) {
            androidx.compose.foundation.BorderStroke(
                1.5.dp,
                Brush.horizontalGradient(listOf(Color(0xFFFF3B5C), Color(0xFFFF7A18)))
            )
        } else {
            null
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (isCurrent) {
                            Brush.horizontalGradient(
                                listOf(Color(0xFFFF3B5C), Color(0xFFFF7A18))
                            )
                        } else {
                            Brush.linearGradient(listOf(Color(0xFF34343F), Color(0xFF26262F)))
                        }
                    )
                    .clickable { if (isPreviewing) onStopPreview() else onPreview() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (isPreviewing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPreviewing) "Sustabdyti" else "Klausytis",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    track.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1
                )
                val details = buildString {
                    append(track.artist)
                    if (track.duration > 0) append(" • ${formatDuration(track.duration)}")
                    if (track.license.isNotBlank() && track.license != track.source) {
                        append(" • ${track.license}")
                    }
                }
                Text(
                    details,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF9CA0AE),
                    maxLines = 1
                )
                if (track.tags.isNotBlank()) {
                    Text(
                        track.tags,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isCurrent) Color(0xFFFF7A18) else Color(0xFFFF7A18).copy(alpha = 0.75f),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFFFF3B5C), Color(0xFFFF7A18))
                            )
                        )
                        .clickable { onSelect() }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Pasirinkti",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun formatDuration(seconds: Int): String {
    val min = seconds / 60
    val sec = seconds % 60
    return "%d:%02d".format(min, sec)
}
