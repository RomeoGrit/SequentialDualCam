package lt.romeo.sequentialdualcam.music

import android.media.MediaPlayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
fun MusicPickerDialog(
    onDismiss: () -> Unit,
    onSelect: (MusicTrack?, Long) -> Unit,
    pixabayKey: String = "",
    onSavePixabayKey: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var tracks by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var searchInput by remember { mutableStateOf("") }
    var submittedQuery by remember { mutableStateOf("instrumental") }
    var retryTick by remember { mutableIntStateOf(0) }
    var showKeyDialog by remember { mutableStateOf(false) }
    var keyInput by remember { mutableStateOf(pixabayKey) }
    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var previewTrackId by remember { mutableStateOf<Long?>(null) }
    var offsetTrack by remember { mutableStateOf<MusicTrack?>(null) }
    var offsetMs by remember { mutableLongStateOf(0L) }

    fun stopPreview() {
        runCatching { previewPlayer?.stop() }
        previewPlayer?.release()
        previewPlayer = null
        previewTrackId = null
    }

    LaunchedEffect(submittedQuery, retryTick, pixabayKey) {
        isLoading = true
        loadError = null
        try {
            tracks = MusicLibrary.searchTracks(submittedQuery, randomize = true, pixabayKey = pixabayKey)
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
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Pasirink muziką",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        stopPreview()
                        onDismiss()
                    }) {
                        Icon(Icons.Filled.Close, contentDescription = "Uždaryti")
                    }
                }

                OutlinedTextField(
                    value = searchInput,
                    onValueChange = { searchInput = it },
                    placeholder = { Text("Ieškoti takelių...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { submittedQuery = searchInput.trim() }) {
                            Icon(Icons.Filled.Search, contentDescription = "Ieškoti")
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
                    shape = RoundedCornerShape(12.dp)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                ) {
                    Text(
                        if (pixabayKey.isNotBlank()) "Šaltinis: Pixabay" else "Šaltinis: Archive.org",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        keyInput = pixabayKey
                        showKeyDialog = true
                    }) {
                        Text("Pixabay raktas")
                    }
                }
                Text(
                    "Instrumentinė muzika iš Archive.org bibliotekos",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )

                val sliderTrack = offsetTrack
                if (sliderTrack != null && sliderTrack.duration > 0) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Fragmento pradžia",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                formatDuration((offsetMs / 1000).toInt()),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = (offsetMs / 1000f).coerceIn(0f, sliderTrack.duration.toFloat()),
                            onValueChange = { sec ->
                                offsetMs = (sec * 1000f).toLong()
                                runCatching { previewPlayer?.seekTo(offsetMs.toInt()) }
                            },
                            valueRange = 0f..sliderTrack.duration.toFloat()
                        )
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
                        TextButton(
                            onClick = {
                                stopPreview()
                                onSelect(null, 0L)
                            },
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Be muzikos")
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            items(tracks) { track ->
                                MusicTrackItem(
                                    track = track,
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

    if (showKeyDialog) {
        AlertDialog(
            onDismissRequest = { showKeyDialog = false },
            title = { Text("Pixabay API raktas") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Nemokamas raktas: prisijunkite pixabay.com su Google paskyra, " +
                            "atsidarykite pixabay.com/api/docs ir nukopijuokite savo raktą. " +
                            "Raktas saugomas tik šiame įrenginyje.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        label = { Text("API raktas") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSavePixabayKey(keyInput.trim())
                    showKeyDialog = false
                }) { Text("Išsaugoti") }
            },
            dismissButton = {
                Row {
                    if (pixabayKey.isNotBlank()) {
                        TextButton(onClick = {
                            onSavePixabayKey("")
                            keyInput = ""
                            showKeyDialog = false
                        }) { Text("Išvalyti") }
                    }
                    TextButton(onClick = { showKeyDialog = false }) { Text("Atšaukti") }
                }
            }
        )
    }
}

@Composable
private fun MusicTrackItem(
    track: MusicTrack,
    isPreviewing: Boolean,
    onPreview: () -> Unit,
    onStopPreview: () -> Unit,
    onSelect: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable { onSelect() },
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalIconButton(
                onClick = { if (isPreviewing) onStopPreview() else onPreview() },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    if (isPreviewing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPreviewing) "Sustabdyti" else "Klausytis"
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    track.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                val details = buildString {
                    append(track.artist)
                    if (track.duration > 0) append(" • ${formatDuration(track.duration)}")
                    if (track.license.isNotBlank()) append(" • ${track.license}")
                }
                Text(
                    details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                if (track.tags.isNotBlank()) {
                    Text(
                        track.tags,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            Button(
                onClick = onSelect,
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text("Pasirinkti", style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
    }
}

private fun formatDuration(seconds: Int): String {
    val min = seconds / 60
    val sec = seconds % 60
    return "%d:%02d".format(min, sec)
}
