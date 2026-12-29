package lt.romeo.sequentialdualcam

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Outline
import android.view.View
import android.media.MediaMetadataRetriever
import android.view.ViewOutlineProvider
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.CameraFront
import androidx.compose.material.icons.filled.CameraRear
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Merge
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.draw.shadow
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lt.romeo.sequentialdualcam.merger.ClipMerger
import lt.romeo.sequentialdualcam.merger.AudioSource
import lt.romeo.sequentialdualcam.merger.MergeRequest
import lt.romeo.sequentialdualcam.music.MusicLibrary
import lt.romeo.sequentialdualcam.music.MusicTrack
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = false
        val scheme = if (android.os.Build.VERSION.SDK_INT >= 31) {
            dynamicDarkColorScheme(this)
        } else {
            darkColorScheme(
                primary = Color(0xFFFFB020),
                onPrimary = Color.Black,
                surface = Color(0xFF131318),
                onSurface = Color(0xFFE5E1E6),
                surfaceVariant = Color(0xFF1F1F27),
                onSurfaceVariant = Color(0xFFACA4B0)
            )
        }
        setContent {
            MaterialTheme(colorScheme = scheme) {
                SequentialDualCamApp()
            }
        }
    }
}

private enum class Phase {
    Idle, RecordingFirst, WaitingSecond, RecordingSecond,
    Ready, Merging, Done, Error
}

// Kūrėjų stiliaus paletė: ryškus akcentas, tamsūs paviršiai.
private val CreatorPink = Color(0xFFFF3B5C)
private val CreatorOrange = Color(0xFFFF7A18)
private val CreatorSheet = Color(0xFF17171E)
private val CreatorCard = Color(0xFF23232E)
private val CreatorSubtle = Color(0xFF9CA0AE)

private fun creatorGradient(): Brush =
    Brush.horizontalGradient(listOf(CreatorPink, CreatorOrange))

@Composable
private fun CreatorActionTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    highlighted: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(if (enabled) Modifier.clickable { onClick() } else Modifier)
            .alpha(if (enabled) 1f else 0.45f)
            .padding(vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .then(
                    if (highlighted) Modifier.background(creatorGradient())
                    else Modifier.background(CreatorCard)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            label,
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun CreatorSecondaryButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(CreatorCard)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                label,
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AudioSourceRow(
    audioSource: AudioSource,
    hasSelectedMusic: Boolean,
    musicLevel: MusicLevel,
    onSelectSource: (AudioSource) -> Unit,
    onMusicClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            "Garsas",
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
            AudioSource.entries.forEach { src ->
                val label = when (src) {
                    AudioSource.SCENE -> "Scena"
                    AudioSource.FACE -> "Veidas"
                    AudioSource.BOTH -> "Abu"
                }
                val selected = audioSource == src
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .then(if (selected) Modifier.background(Color.White) else Modifier)
                        .clickable { onSelectSource(src) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color.Black else CreatorSubtle,
                        maxLines = 1
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .then(
                    if (hasSelectedMusic) Modifier.background(creatorGradient())
                    else Modifier.background(CreatorCard)
                )
                .clickable { onMusicClick() }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.MusicNote,
                    contentDescription = "Foninė muzika",
                    modifier = Modifier.size(18.dp),
                    tint = if (hasSelectedMusic) Color.White else CreatorSubtle
                )
                Spacer(Modifier.width(6.dp))
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    listOf(4.dp, 7.dp, 10.dp).forEachIndexed { index, barHeight ->
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(barHeight)
                                .clip(RoundedCornerShape(1.5.dp))
                                .then(
                                    if (hasSelectedMusic) {
                                        Modifier.background(
                                            if (index < musicLevel.bars) Color.White
                                            else Color.White.copy(alpha = 0.35f)
                                        )
                                    } else {
                                        Modifier.border(
                                            1.dp,
                                            CreatorSubtle,
                                            RoundedCornerShape(1.5.dp)
                                        )
                                    }
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SequentialDualCamApp() {
    val context = LocalContext.current
    val lifecycleOwner = remember(context) { context as LifecycleOwner }
    val scope = rememberCoroutineScope()
    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
        }
    }
    // Separate view for the second take: reusing previewView in two
    // different AndroidView branches froze/crashed the app when the
    // first take ended and the preview had to move into the corner.
    val pipPreviewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            // COMPATIBLE uses TextureView which can be clipped by
            // outlines; PERFORMANCE uses SurfaceView which overflows.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            clipChildren = true
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    val radiusPx = 12f * view.resources.displayMetrics.density
                    outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
                }
            }
        }
    }
    val recorder = remember(context, previewView) {
        SequentialRecorder(context, lifecycleOwner, previewView)
    }

    var hasPermissions by remember(context) {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(
                    context, Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasPermissions = grants.values.all { it }
    }

    var phase by remember { mutableStateOf(Phase.Idle) }
    var layoutKind by remember { mutableStateOf(LayoutKind.RECT_BR) }
    var templateCategory by remember { mutableStateOf(TemplateCategory.RECT) }
    var primaryFront by remember { mutableStateOf(false) }
    var firstFront by remember { mutableStateOf(false) }
    var firstDurationMs by remember { mutableLongStateOf(0L) }
    var appliedLayoutKind by remember { mutableStateOf<LayoutKind?>(null) }
    var appliedPrimaryFront by remember { mutableStateOf<Boolean?>(null) }
    var secondHandleState by remember { mutableStateOf<RecordingHandle?>(null) }
    var secondAutoJob by remember { mutableStateOf<Job?>(null) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var mergeProgress by remember { mutableStateOf(0f) }
    var mergeStatus by remember { mutableStateOf("Jungiama…") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var firstFile by remember { mutableStateOf<File?>(null) }
    var secondFile by remember { mutableStateOf<File?>(null) }
    var resultFile by remember { mutableStateOf<File?>(null) }
    var savedToGallery by remember { mutableStateOf(false) }
    var fullscreenPlayer by remember { mutableStateOf(false) }
    var editingMode by remember { mutableStateOf(false) }
    var audioSource by remember { mutableStateOf(AudioSource.FACE) }
    var selectedMusic by remember { mutableStateOf<MusicTrack?>(null) }
    var selectedMusicOffsetMs by remember { mutableLongStateOf(0L) }
    var musicLevel by remember { mutableStateOf(MusicLevel.FULL) }
    var showMusicPicker by remember { mutableStateOf(false) }
    var showAudioSettings by remember { mutableStateOf(false) }


    var playerPlaying by remember { mutableStateOf(false) }
    var playerEnded by remember { mutableStateOf(false) }
    val fullscreenVideoView = remember(context) { VideoView(context) }
    var firstHandle by remember { mutableStateOf<RecordingHandle?>(null) }
    var takeStartedAt by remember { mutableLongStateOf(0L) }
    var previewBackFrame by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var previewFrontFrame by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var secondCountdown by remember { mutableIntStateOf(0) }
    var waitingVideoView by remember { mutableStateOf<VideoView?>(null) }

    fun lensFor(front: Boolean): Int =
        if (front) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK

    LaunchedEffect(hasPermissions) {
        if (hasPermissions) {
            runCatching {
                recorder.init()
                recorder.bind(lensFor(firstFront))
            }.onFailure { errorMessage = it.message; phase = Phase.Error }
        }
    }

    LaunchedEffect(firstFront) {
        if (hasPermissions && (phase == Phase.Idle || phase == Phase.Error)) {
            runCatching { recorder.switchTo(lensFor(firstFront)) }
        }
    }

    LaunchedEffect(phase) {
        if (phase == Phase.RecordingFirst || phase == Phase.RecordingSecond) {
            while (true) {
                elapsedMs = SystemClock.elapsedRealtime() - takeStartedAt
                delay(200)
            }
        }
    }

    fun recordingsDir(): File =
        File(context.cacheDir, "recordings").apply { mkdirs() }

    // Ankstesnio proceso įrašai visada našlaičiai (būsena nepersistuoja) —
    // išvalome juos paleidžiant, kad cache neaugtų neribotai.
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            runCatching {
                recordingsDir().listFiles()?.forEach { file ->
                    val name = file.name
                    if (name.startsWith("first_") ||
                        name.startsWith("second_") ||
                        name.startsWith("sequentialdualcam_") ||
                        name.startsWith("gallery_first_")
                    ) {
                        file.delete()
                    }
                }
            }
        }
    }

    // Atidaro video iš galerijos ir naudoja jį kaip pirmą įrašą (pagal
    // Scena/Veidas jungiklį) — toliau tas pats antras įrašas ir sujungimas.
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    val file = File(
                        recordingsDir(),
                        "gallery_first_${System.currentTimeMillis()}.mp4"
                    )
                    val input = context.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Nepavyko atidaryti vaizdo įrašo")
                    input.use { stream ->
                        file.outputStream().use { stream.copyTo(it) }
                    }
                    val durationMs = runCatching {
                        val retriever = MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(file.absolutePath)
                            retriever.extractMetadata(
                                MediaMetadataRetriever.METADATA_KEY_DURATION
                            )?.toLongOrNull() ?: 0L
                        } finally {
                            runCatching { retriever.release() }
                        }
                    }.getOrDefault(0L)
                    withContext(Dispatchers.Main) {
                        errorMessage = null
                        savedToGallery = false
                        resultFile = null
                        secondFile = null
                        editingMode = false
                        firstFile = file
                        firstDurationMs = durationMs.coerceAtLeast(1_000L)
                        elapsedMs = 0
                        recorder.switchTo(lensFor(!firstFront), pipPreviewView)
                        phase = Phase.WaitingSecond
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        errorMessage = e.message
                        phase = Phase.Error
                    }
                }
            }
        }
    }

    fun startFirstTake() {
        scope.launch {
            try {
                errorMessage = null
                savedToGallery = false
                resultFile = null
                firstFile = null
                secondFile = null
                recorder.switchTo(lensFor(firstFront))
                val file = File(recordingsDir(), "first_${System.currentTimeMillis()}.mp4")
                val handle = recorder.startRecording(file, withAudio = true)
                firstHandle = handle
                takeStartedAt = SystemClock.elapsedRealtime()
                elapsedMs = 0
                phase = Phase.RecordingFirst
            } catch (e: Exception) {
                errorMessage = e.message
                phase = Phase.Error
            }
        }
    }

    fun stopFirstAndRecordSecond() {
        val handle = firstHandle ?: return
        scope.launch {
            try {
                handle.stop()
                val firstResult = handle.result.await()
                if (firstResult.error != null) {
                    errorMessage = firstResult.error.message
                    phase = Phase.Error
                    return@launch
                }
                firstFile = firstResult.file
                firstDurationMs = firstResult.durationMs.coerceAtLeast(1_000L)
                elapsedMs = 0

                recorder.switchTo(lensFor(!firstFront), pipPreviewView)
                phase = Phase.WaitingSecond
            } catch (e: Exception) {
                errorMessage = e.message
                phase = Phase.Error
            }
        }
    }

    fun stopSecondTake() {
        if (phase != Phase.RecordingSecond) return
        val handle = secondHandleState ?: return
        secondAutoJob?.cancel()
        secondAutoJob = null
        scope.launch {
            try {
                handle.stop()
                val secondResult = handle.result.await()
                if (secondResult.error != null) {
                    errorMessage = secondResult.error.message
                    phase = Phase.Error
                    return@launch
                }
                secondFile = secondResult.file
                runCatching { recorder.releaseCamera() }
                runCatching {
                    previewBackFrame = extractFirstFrame(
                        if (firstFront) secondResult.file else firstFile!!
                    )
                    previewFrontFrame = extractFirstFrame(
                        if (firstFront) firstFile!! else secondResult.file
                    )
                }
                phase = Phase.Ready
            } catch (e: Exception) {
                errorMessage = e.message
                phase = Phase.Error
            }
        }
    }

    fun startSecondTake() {
        if (phase != Phase.WaitingSecond || secondCountdown > 0) return
        scope.launch {
            try {
                // Freeze the first take on its first frame, count down
                // 2..1, then play it back and start recording in sync.
                waitingVideoView?.pause()
                waitingVideoView?.seekTo(0)
                for (sec in 2 downTo 1) {
                    secondCountdown = sec
                    delay(1000)
                }
                secondCountdown = 0
                waitingVideoView?.seekTo(0)
                waitingVideoView?.start()
                val second = File(
                    recordingsDir(),
                    "second_${System.currentTimeMillis()}.mp4"
                )
                val handle = recorder.startRecording(second, withAudio = true)
                secondHandleState = handle
                takeStartedAt = SystemClock.elapsedRealtime()
                elapsedMs = 0
                phase = Phase.RecordingSecond
                secondAutoJob = scope.launch {
                    delay(firstDurationMs)
                    stopSecondTake()
                }
            } catch (e: Exception) {
                errorMessage = e.message
                phase = Phase.Error
            }
        }
    }

    fun mergeNow() {
        val first = firstFile
        val second = secondFile
        if (first == null || second == null) return
        val backPath = if (firstFront) second.absolutePath else first.absolutePath
        val frontPath = if (firstFront) first.absolutePath else second.absolutePath
        val audioPath = first.absolutePath
        val spec = Layouts.spec(layoutKind, primaryFront)
        val out = File(
            recordingsDir(),
            "sequentialdualcam_${System.currentTimeMillis()}.mp4"
        )
        appliedLayoutKind = layoutKind
        appliedPrimaryFront = primaryFront
        savedToGallery = false
        phase = Phase.Merging
        mergeProgress = 0f
        mergeStatus = "Jungiama…"
        scope.launch(Dispatchers.IO) {
            try {
                val musicFile = selectedMusic?.let { track ->
                    mergeStatus = "Atsisiunčiamas audio…"
                    runCatching { MusicLibrary.downloadTrack(context, track) }.getOrNull()
                }
                mergeStatus = "Jungiama…"
                val result = ClipMerger(
                    MergeRequest(
                        backPath = backPath,
                        frontPath = frontPath,
                        audioPath = audioPath,
                        outputPath = out.absolutePath,
                        backRect = spec.backRect,
                        frontRect = spec.frontRect,
                        backRadiusPx = spec.backRadiusPx,
                        frontRadiusPx = spec.frontRadiusPx,
                        mirrorFront = true,
                        primaryFront = primaryFront,
                        audioSource = audioSource,
                        musicPath = musicFile?.absolutePath,
                        musicGain = musicLevel.gain,
                        musicDucking = true,
                        musicStartOffsetMs = selectedMusicOffsetMs,
                        backDiag = spec.backDiag,
                        frontDiag = spec.frontDiag,
                        backShape = spec.backShape,
                        frontShape = spec.frontShape,
                        diagGapPx = spec.diagGapPx
                    )
                ) { fraction -> mergeProgress = fraction }.run()
                withContext(Dispatchers.Main) {
                    resultFile = File(result.path)
                    phase = Phase.Done
                }
            } catch (e: Exception) {
                android.util.Log.e("SequentialDualCam", "merge failed", e)
                withContext(Dispatchers.Main) {
                    errorMessage = e.toString()
                    phase = Phase.Error
                }
            }
        }
    }

    fun resetAll() {
        secondAutoJob?.cancel()
        secondAutoJob = null
        secondHandleState = null
        firstHandle = null
        firstFile = null
        secondFile = null
        resultFile = null
        fullscreenVideoView.stopPlayback()
        fullscreenPlayer = false
        savedToGallery = false
        errorMessage = null
        firstDurationMs = 0
        elapsedMs = 0
        // „Iš naujo" anuliuoja viską į pradinę būseną.
        selectedMusic = null
        selectedMusicOffsetMs = 0L
        musicLevel = MusicLevel.FULL
        audioSource = AudioSource.FACE
        layoutKind = LayoutKind.RECT_BR
        templateCategory = TemplateCategory.RECT
        primaryFront = false
        appliedLayoutKind = null
        appliedPrimaryFront = null
        firstFront = false
        editingMode = false
        secondCountdown = 0
        phase = Phase.Idle
        scope.launch {
            runCatching { recorder.switchTo(lensFor(firstFront)) }
        }
    }

    val busy = phase == Phase.RecordingFirst ||
        phase == Phase.WaitingSecond ||
        phase == Phase.RecordingSecond ||
        phase == Phase.Merging

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .zIndex(1f)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF14213D)),
                contentAlignment = Alignment.Center
            ) {
                // Replica of the launcher icon (white frame + red dot).
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val s = size.width / 108f
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(34f * s, 22f * s),
                        size = Size(40f * s, 64f * s),
                        cornerRadius = CornerRadius(6f * s, 6f * s)
                    )
                    drawCircle(
                        color = Color(0xFFFF6B6B),
                        radius = 16f * s,
                        center = Offset(66f * s, 66f * s)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "SequentialDualCam",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
                Text(
                    "Scena + veidas • 9:16",
                    color = CreatorSubtle,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1
                )
            }

        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(20.dp))
                .clipToBounds()
        ) {
            val done = resultFile
            val firstClip = firstFile
            if (phase == Phase.Done && !editingMode && done != null) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoPath(done.absolutePath)
                            setOnPreparedListener { start() }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { fullscreenPlayer = true }
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable { fullscreenPlayer = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Fullscreen,
                        contentDescription = "Viso ekrano peržiūra",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            } else if (
                (phase == Phase.WaitingSecond || phase == Phase.RecordingSecond) &&
                firstClip != null
            ) {
                // While filming the second take, the first take plays back
                // full-screen (muted, looping) and the live camera moves
                // into a small picture-in-picture corner.
                key(firstClip.absolutePath) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                waitingVideoView = this
                                setVideoPath(firstClip.absolutePath)
                                setOnPreparedListener { player ->
                                    player.isLooping = true
                                    player.setVolume(0f, 0f)
                                    player.start()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                        .size(width = 120.dp, height = 160.dp)
                        .clipToBounds()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(12.dp))
                ) {
                    AndroidView(
                        factory = { pipPreviewView },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (secondCountdown > 0) {
                    Text(
                        secondCountdown.toString(),
                        color = Color.White,
                        fontSize = 110.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            } else if (phase == Phase.Merging) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CircularProgressIndicator(
                            progress = { mergeProgress },
                            modifier = Modifier.size(64.dp)
                        )
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                mergeStatus,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "${(mergeProgress * 100).toInt()} %",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else if (
                (phase == Phase.Ready || (phase == Phase.Done && editingMode)) &&
                previewBackFrame != null && previewFrontFrame != null
            ) {
                // Static composite preview using the first frame of each
                // clip, laid out according to the selected template.
                val spec = Layouts.spec(layoutKind, primaryFront)
                val backBmp = previewBackFrame!!
                val frontBmp = previewFrontFrame!!
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    // Fit 9:16 within available space.
                    val availW = maxWidth
                    val availH = maxHeight
                    val previewW = minOf(availW, availH * 9f / 16f)
                    val previewH = previewW * 16f / 9f
                    Canvas(
                        modifier = Modifier
                            .width(previewW)
                            .height(previewH)
                            .clip(RoundedCornerShape(20.dp))
                    ) {
                    val w = size.width
                    val h = size.height
                    fun drawFrame(
                        bmp: android.graphics.Bitmap,
                        rect: FloatArray,
                        diag: FloatArray?,
                        radiusPx: Float,
                        shape: ClipShape
                    ) {
                        val left = rect[0] * w
                        val top = rect[1] * h
                        val rw = rect[2] * w
                        val rh = rect[3] * h
                        if (rw <= 0f || rh <= 0f) return
                        val srcAspect = bmp.width.toFloat() / bmp.height
                        val dstAspect = rw / rh
                        val scale: Float
                        if (srcAspect > dstAspect) {
                            scale = rh / bmp.height.toFloat()
                        } else {
                            scale = rw / bmp.width.toFloat()
                        }
                        val scaledW = bmp.width * scale
                        val scaledH = bmp.height * scale
                        val offsetX = (rw - scaledW) / 2f
                        val offsetY = (rh - scaledH) / 2f
                        drawIntoCanvas { canvas ->
                            canvas.save()
                            // Apply template shape: circle for bubble,
                            // rounded rect for others, plain rect for split.
                            val isCircle = radiusPx > minOf(rw, rh) / 2f - 1f
                            if (shape == ClipShape.STAR) {
                                val path = android.graphics.Path()
                                starUnitPoints().forEachIndexed { idx, pt ->
                                    val px = left + pt.x * rw
                                    val py = top + pt.y * rh
                                    if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                                }
                                path.close()
                                canvas.nativeCanvas.clipPath(path)
                            } else if (diag != null) {
                                // Clip along the diagonal using a polygon.
                                val poly = clippedUnitPolygon(diag)
                                if (poly.size >= 3) {
                                    val path = android.graphics.Path()
                                    poly.forEachIndexed { i, pt ->
                                        val px = left + pt.x * rw
                                        val py = top + pt.y * rh
                                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                                    }
                                    path.close()
                                    canvas.nativeCanvas.clipPath(path)
                                } else {
                                    canvas.nativeCanvas.clipRect(left, top, left + rw, top + rh)
                                }
                            } else if (isCircle) {
                                canvas.nativeCanvas.clipPath(
                                    android.graphics.Path().apply {
                                        addOval(
                                            android.graphics.RectF(
                                                left, top,
                                                left + rw, top + rh
                                            ),
                                            android.graphics.Path.Direction.CW
                                        )
                                    }
                                )
                            } else if (radiusPx > 0.5f) {
                                canvas.nativeCanvas.clipPath(
                                    android.graphics.Path().apply {
                                        addRoundRect(
                                            android.graphics.RectF(
                                                left, top,
                                                left + rw, top + rh
                                            ),
                                            radiusPx, radiusPx,
                                            android.graphics.Path.Direction.CW
                                        )
                                    }
                                )
                            } else {
                                canvas.nativeCanvas.clipRect(left, top, left + rw, top + rh)
                            }
                            canvas.nativeCanvas.drawBitmap(
                                bmp,
                                null,
                                android.graphics.RectF(
                                    left + offsetX, top + offsetY,
                                    left + offsetX + scaledW, top + offsetY + scaledH
                                ),
                                null
                            )
                            canvas.restore()
                        }
                    }
                    if (primaryFront) {
                        drawFrame(frontBmp, spec.frontRect, spec.frontDiag, spec.frontRadiusPx, spec.frontShape)
                        drawFrame(backBmp, spec.backRect, spec.backDiag, spec.backRadiusPx, spec.backShape)
                    } else {
                        drawFrame(backBmp, spec.backRect, spec.backDiag, spec.backRadiusPx, spec.backShape)
                        drawFrame(frontBmp, spec.frontRect, spec.frontDiag, spec.frontRadiusPx, spec.frontShape)
                    }
                    }
                }
            } else {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (phase == Phase.RecordingFirst || phase == Phase.RecordingSecond) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(Color.Red)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        formatElapsed(elapsedMs),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            val hint = when (phase) {
                Phase.Idle -> if (firstFront) {
                    "Pirmas įrašas – veidas"
                } else {
                    "Pirmas įrašas – scena"
                }
                Phase.RecordingFirst -> ""
                Phase.WaitingSecond -> ""
                Phase.RecordingSecond -> ""
                Phase.Ready -> ""
                Phase.Merging -> ""
                Phase.Done -> ""
                Phase.Error -> "Klaida"
            }
            Text(
                hint,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
            )
        }

        if (!hasPermissions) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Reikia kameros ir mikrofono leidimų.",
                    color = MaterialTheme.colorScheme.onSurface
                )
                Button(
                    onClick = {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.CAMERA,
                                Manifest.permission.RECORD_AUDIO
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Prašyti leidimų") }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(CreatorSheet)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 40.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.18f))
                )
                if (phase == Phase.Ready || (phase == Phase.Done && editingMode)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "Išdėstymas",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            "2 žingsnis — parink langą ir sujunk",
                            color = CreatorSubtle,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(TemplateCategory.entries.toList()) { cat ->
                            val selected = templateCategory == cat
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        templateCategory = cat
                                        layoutKind = Layouts.defaultKind(cat)
                                    }
                                    .padding(vertical = 2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .then(
                                            if (selected) Modifier.background(creatorGradient())
                                            else Modifier.background(CreatorCard)
                                        )
                                        .then(
                                            if (selected) Modifier else Modifier.border(
                                                1.dp,
                                                Color.White.copy(alpha = 0.08f),
                                                RoundedCornerShape(16.dp)
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CategoryGlyph(
                                        category = cat,
                                        tint = if (selected) Color.White else CreatorSubtle
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "Fokusas",
                                color = CreatorSubtle,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            val sceneIconColor = Color.White
                            val faceIconColor = Color(0xFF8F98A3)
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(CreatorCard)
                                    .border(
                                        1.dp,
                                        Color.White.copy(alpha = 0.08f),
                                        RoundedCornerShape(18.dp)
                                    )
                                    .then(if (!busy) Modifier.clickable { primaryFront = !primaryFront } else Modifier)
                                    .padding(8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.size(30.dp)) {
                                    val w = size.width
                                    val h = size.height
                                    if (primaryFront) {
                                        // Face (gray) is primary: large top-left.
                                        // Scene (white) is secondary: small bottom-right.
                                        drawRect(
                                            color = faceIconColor,
                                            topLeft = Offset(0f, 0f),
                                            size = Size(w * 0.62f, h * 0.62f)
                                        )
                                        drawRect(
                                            color = sceneIconColor,
                                            topLeft = Offset(w * 0.58f, h * 0.58f),
                                            size = Size(w * 0.42f, h * 0.42f)
                                        )
                                    } else {
                                        // Scene (white) is primary: large top-left.
                                        // Face (gray) is secondary: small bottom-right.
                                        drawRect(
                                            color = sceneIconColor,
                                            topLeft = Offset(0f, 0f),
                                            size = Size(w * 0.62f, h * 0.62f)
                                        )
                                        drawRect(
                                            color = faceIconColor,
                                            topLeft = Offset(w * 0.58f, h * 0.58f),
                                            size = Size(w * 0.42f, h * 0.42f)
                                        )
                                    }
                                }
                            }
                        }
                        LazyRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(LayoutKind.entries.filter { it.category == templateCategory }) { kind ->
                                LayoutThumbnail(
                                    kind = kind,
                                    selected = kind == layoutKind,
                                    primaryFront = primaryFront,
                                    enabled = !busy,
                                    onClick = { layoutKind = kind }
                                )
                            }
                        }
                    }
                }

                when (phase) {
                    Phase.Idle, Phase.Error -> {
                        if (phase == Phase.Error && errorMessage != null) {
                            Text(
                                errorMessage!!,
                                color = Color(0xFFFF8A80),
                                fontSize = 13.sp
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { firstFront = !firstFront }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(CreatorCard)
                                        .border(
                                            1.dp,
                                            Color.White.copy(alpha = 0.08f),
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        if (firstFront) {
                                            Icons.Filled.Face
                                        } else {
                                            Icons.Filled.Image
                                        },
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Text(
                                    if (firstFront) "Veidas" else "Scena",
                                    color = CreatorSubtle,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            ShutterButton(
                                recording = false,
                                enabled = true,
                                onClick = { startFirstTake() }
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        galleryLauncher.launch(
                                            androidx.activity.result.PickVisualMediaRequest(
                                                ActivityResultContracts.PickVisualMedia.VideoOnly
                                            )
                                        )
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(CreatorCard)
                                        .border(
                                            1.dp,
                                            Color.White.copy(alpha = 0.08f),
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.VideoLibrary,
                                        contentDescription = "Atidaryti vaizdo įrašą iš galerijos",
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Text(
                                    "Galerija",
                                    color = CreatorSubtle,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    Phase.RecordingFirst -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            ShutterButton(
                                recording = true,
                                enabled = true,
                                onClick = { stopFirstAndRecordSecond() }
                            )
                        }
                    }
                    Phase.WaitingSecond -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            ShutterButton(
                                recording = false,
                                enabled = true,
                                onClick = { startSecondTake() }
                            )
                        }
                        Text(
                            "Kai pasiruoši – spausk įrašyti",
                            color = Color.Gray,
                            fontSize = 11.sp,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }
                    Phase.RecordingSecond -> {
                        val remainingSeconds =
                            (((firstDurationMs - elapsedMs).coerceAtLeast(0L)) + 999L) / 1000L
                        LinearProgressIndicator(
                            progress = {
                                if (firstDurationMs > 0) {
                                    (elapsedMs.toFloat() / firstDurationMs)
                                        .coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            "Likę ~${remainingSeconds}s – spausk, jei nori baigti anksčiau",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            ShutterButton(
                                recording = true,
                                enabled = true,
                                onClick = { stopSecondTake() }
                            )
                        }
                    }
                    Phase.Ready -> {
                        AudioSourceRow(
                            audioSource = audioSource,
                            hasSelectedMusic = selectedMusic != null,
                            musicLevel = musicLevel,
                            onSelectSource = { audioSource = it },
                            onMusicClick = { showMusicPicker = true }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(2f)
                                    .height(50.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(creatorGradient())
                                    .clickable { mergeNow() },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Filled.Merge,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "Sujungti",
                                        color = Color.White,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                            CreatorSecondaryButton(
                                label = "Iš naujo",
                                icon = Icons.Filled.Refresh,
                                onClick = { resetAll() },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Phase.Merging -> {
                        // Progress is shown in the centre preview only.
                    }
                    Phase.Done -> {
                        if (editingMode) {
                            // Editing: show re-film options + merge button.
                            Text(
                                "Perfilmuoti",
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CreatorSecondaryButton(
                                    label = "Sceną",
                                    icon = Icons.Filled.Videocam,
                                    onClick = {
                                        editingMode = false
                                        startFirstTake()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                CreatorSecondaryButton(
                                    label = "Veidą",
                                    icon = Icons.Filled.Face,
                                    onClick = {
                                        editingMode = false
                                        if (firstFile != null) {
                                            scope.launch {
                                                runCatching {
                                                    recorder.switchTo(lensFor(!firstFront), pipPreviewView)
                                                }
                                                phase = Phase.WaitingSecond
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            AudioSourceRow(
                                audioSource = audioSource,
                                hasSelectedMusic = selectedMusic != null,
                                musicLevel = musicLevel,
                                onSelectSource = { audioSource = it },
                                onMusicClick = { showMusicPicker = true }
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .weight(2f)
                                        .height(50.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(creatorGradient())
                                        .clickable { mergeNow(); editingMode = false },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Filled.Merge,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            "Perkurti",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                                CreatorSecondaryButton(
                                    label = "Atšaukti",
                                    icon = Icons.Filled.Close,
                                    onClick = { editingMode = false },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            // Done: ryškios kūrėjo plytelės vienoje eilutėje.
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.Top,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(Modifier.weight(1f)) {
                                    CreatorActionTile(
                                        label = if (savedToGallery) "Išsaugota" else "Į galeriją",
                                        icon = Icons.Filled.Check,
                                        highlighted = true,
                                        enabled = !savedToGallery,
                                        onClick = {
                                            val file = resultFile
                                            if (file != null) {
                                                scope.launch {
                                                    savedToGallery =
                                                        withContext(Dispatchers.IO) {
                                                            saveToGallery(context, file)
                                                        }
                                                }
                                            }
                                        }
                                    )
                                }
                                Box(Modifier.weight(1f)) {
                                    CreatorActionTile(
                                        label = "Dalintis",
                                        icon = Icons.Filled.Share,
                                        onClick = { resultFile?.let { shareVideo(context, it) } }
                                    )
                                }
                                Box(Modifier.weight(1f)) {
                                    CreatorActionTile(
                                        label = "Redaguoti",
                                        icon = Icons.Filled.Edit,
                                        onClick = {
                                            editingMode = true
                                        }
                                    )
                                }
                                Box(Modifier.weight(1f)) {
                                    CreatorActionTile(
                                        label = "Iš naujo",
                                        icon = Icons.Filled.Refresh,
                                        onClick = { resetAll() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (showMusicPicker) {
        lt.romeo.sequentialdualcam.music.MusicPickerDialog(
            onDismiss = { showMusicPicker = false },
            musicLevel = musicLevel,
            onMusicLevelChange = { musicLevel = it },
            selectedMusic = selectedMusic,
            selectedMusicOffsetMs = selectedMusicOffsetMs,

            onSelect = { track, offsetMs ->
                selectedMusic = track
                selectedMusicOffsetMs = offsetMs
                showMusicPicker = false
            }
        )
    }

    val doneFile = resultFile
    if (fullscreenPlayer && doneFile != null) {
        Dialog(
            onDismissRequest = {
                fullscreenVideoView.stopPlayback()
                fullscreenPlayer = false
            },
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false
            )
        ) {
            LaunchedEffect(doneFile.absolutePath) {
                fullscreenVideoView.setVideoPath(doneFile.absolutePath)
                fullscreenVideoView.setOnPreparedListener { mp ->
                    playerPlaying = true
                    playerEnded = false
                    mp.start()
                }
                fullscreenVideoView.setOnCompletionListener {
                    playerPlaying = false
                    playerEnded = true
                }
                fullscreenVideoView.start()
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = { fullscreenVideoView },
                    modifier = Modifier.fillMaxSize()
                )
                FilledTonalIconButton(
                    onClick = {
                        fullscreenVideoView.stopPlayback()
                        fullscreenPlayer = false
                    },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp)
                        .size(48.dp)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Uždaryti")
                }
                FilledTonalIconButton(
                    onClick = {
                        if (playerEnded) {
                            fullscreenVideoView.seekTo(0)
                            fullscreenVideoView.start()
                            playerEnded = false
                            playerPlaying = true
                        } else if (playerPlaying) {
                            fullscreenVideoView.pause()
                            playerPlaying = false
                        } else {
                            fullscreenVideoView.start()
                            playerPlaying = true
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 32.dp)
                        .size(72.dp)
                ) {
                    Icon(
                        if (playerPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (playerPlaying) {
                            "Pristabdyti"
                        } else {
                            "Groti"
                        },
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ShutterButton(recording: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .shadow(12.dp, CircleShape, ambientColor = Color.Red.copy(alpha = 0.45f))
            .size(80.dp)
            .clip(CircleShape)
            .background(Color.White)
            .clickable(enabled = enabled) { onClick() }
            .padding(5.dp)
            .clip(CircleShape)
            .background(Color(0xFF0D0D12)),
        contentAlignment = Alignment.Center
    ) {
        if (recording) {
            Box(
                Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(CreatorPink)
            )
        } else {
            Box(
                Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(creatorGradient())
            )
        }
    }
}

@Composable
private fun CategoryGlyph(category: TemplateCategory, tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        when (category) {
            TemplateCategory.CIRCLE -> {
                drawCircle(
                    color = tint,
                    radius = minOf(w, h) / 2f,
                    center = Offset(w / 2f, h / 2f)
                )
            }
            TemplateCategory.RECT -> {
                // Portrait rounded rectangle (slightly widened glyph).
                val rw = w * 0.69f
                val rh = h * 0.84f
                drawRoundRect(
                    color = tint,
                    topLeft = Offset((w - rw) / 2f, (h - rh) / 2f),
                    size = Size(rw, rh),
                    cornerRadius = CornerRadius(w * 0.16f, w * 0.16f)
                )
            }
            TemplateCategory.SQUARE -> {
                val side = minOf(w, h) * 0.8f
                drawRect(
                    color = tint,
                    topLeft = Offset((w - side) / 2f, (h - side) / 2f),
                    size = Size(side, side)
                )
            }
            TemplateCategory.STAR -> {
                val path = Path()
                starUnitPoints().forEachIndexed { index, point ->
                    val px = point.x * w
                    val py = point.y * h
                    if (index == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                drawPath(path, tint)
            }
            TemplateCategory.HORIZONTAL -> {
                val gap = h * 0.12f
                val halfH = (h - gap) / 2f
                drawRect(
                    color = tint,
                    topLeft = Offset(0f, 0f),
                    size = Size(w, halfH)
                )
                drawRect(
                    color = tint,
                    topLeft = Offset(0f, halfH + gap),
                    size = Size(w, halfH)
                )
            }
            TemplateCategory.VERTICAL -> {
                val gap = w * 0.12f
                val halfW = (w - gap) / 2f
                drawRect(
                    color = tint,
                    topLeft = Offset(0f, 0f),
                    size = Size(halfW, h)
                )
                drawRect(
                    color = tint,
                    topLeft = Offset(halfW + gap, 0f),
                    size = Size(halfW, h)
                )
            }
        }
    }
}

private fun starUnitPoints(): List<Offset> {
    val pts = mutableListOf<Offset>()
    for (i in 0 until 10) {
        val ang = -Math.PI / 2.0 + i * Math.PI / 5.0
        val r = if (i % 2 == 0) 0.5f else 0.225f
        pts.add(
            Offset(
                0.5f + kotlin.math.cos(ang).toFloat() * r,
                0.5f + kotlin.math.sin(ang).toFloat() * r
            )
        )
    }
    return pts
}

private fun clippedUnitPolygon(diag: FloatArray): List<Offset> {
    // Shader diag uses y-up uv; canvas coords here are y-down normalized.
    val a = diag[0]
    val b = -diag[1]
    val c = diag[1] + diag[2]
    var poly = listOf(
        Offset(0f, 0f),
        Offset(1f, 0f),
        Offset(1f, 1f),
        Offset(0f, 1f)
    )
    val out = mutableListOf<Offset>()
    fun value(p: Offset): Float = a * p.x + b * p.y + c
    fun intersect(p1: Offset, p2: Offset): Offset {
        val v1 = value(p1)
        val t = v1 / (v1 - value(p2))
        return Offset(p1.x + (p2.x - p1.x) * t, p1.y + (p2.y - p1.y) * t)
    }
    for (i in poly.indices) {
        val cur = poly[i]
        val prev = poly[(i + poly.size - 1) % poly.size]
        val curIn = value(cur) <= 0f
        val prevIn = value(prev) <= 0f
        if (curIn && prevIn) {
            out.add(cur)
        } else if (prevIn && !curIn) {
            out.add(intersect(prev, cur))
        } else if (!prevIn && curIn) {
            out.add(intersect(prev, cur))
            out.add(cur)
        }
    }
    if (out.isNotEmpty()) poly = out
    return poly
}

@Composable
private fun LayoutThumbnail(
    kind: LayoutKind,
    selected: Boolean,
    primaryFront: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val spec = remember(kind, primaryFront) { Layouts.spec(kind, primaryFront) }
    val backPoly = spec.backDiag?.let { clippedUnitPolygon(it) }
    val frontPoly = spec.frontDiag?.let { clippedUnitPolygon(it) }
    val backCenter = if (backPoly != null) {
        Offset(
            backPoly.map { it.x }.average().toFloat(),
            backPoly.map { it.y }.average().toFloat()
        )
    } else {
        Offset(
            spec.backRect[0] + spec.backRect[2] / 2f,
            spec.backRect[1] + spec.backRect[3] / 2f
        )
    }
    val frontCenter = if (frontPoly != null) {
        Offset(
            frontPoly.map { it.x }.average().toFloat(),
            frontPoly.map { it.y }.average().toFloat()
        )
    } else {
        Offset(
            spec.frontRect[0] + spec.frontRect[2] / 2f,
            spec.frontRect[1] + spec.frontRect[3] / 2f
        )
    }
    val thumbWidthDp = 56f
    val thumbHeightDp = thumbWidthDp * 16f / 9f
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(64.dp)
            .clickable(enabled = enabled) { onClick() }
    ) {
        Box(
            modifier = Modifier
                .width(thumbWidthDp.dp)
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(16.dp))
                .background(CreatorCard)
                .border(
                    if (selected) 2.dp else 1.dp,
                    if (selected) CreatorPink else Color.White.copy(alpha = 0.08f),
                    RoundedCornerShape(16.dp)
                )
                .then(
                    if (selected) Modifier.shadow(
                        8.dp,
                        RoundedCornerShape(16.dp),
                        ambientColor = CreatorPink.copy(alpha = 0.45f)
                    ) else Modifier
                )
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                fun drawRect(rect: FloatArray, radiusFraction: Float, color: Color) {
                    val radiusPx = when {
                        radiusFraction > 0.9f -> minOf(rect[2] * w, rect[3] * h) / 2f
                        radiusFraction > 0f -> radiusFraction * w
                        else -> 0f
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(rect[0] * w, rect[1] * h),
                        size = Size(rect[2] * w, rect[3] * h),
                        cornerRadius = CornerRadius(radiusPx, radiusPx)
                    )
                }
                val backRadiusFraction =
                    if (spec.backRadiusPx > 100f) 1.1f else spec.backRadiusPx / 720f
                val frontRadiusFraction =
                    if (spec.frontRadiusPx > 100f) 1.1f else spec.frontRadiusPx / 720f
                fun drawStar(rect: FloatArray, color: Color) {
                    val path = Path()
                    starUnitPoints().forEachIndexed { index, point ->
                        val px = (rect[0] + point.x * rect[2]) * w
                        val py = (rect[1] + point.y * rect[3]) * h
                        if (index == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    path.close()
                    drawPath(path, color)
                }
                fun drawPoly(poly: List<Offset>, color: Color) {
                    val path = Path()
                    poly.forEachIndexed { index, point ->
                        if (index == 0) {
                            path.moveTo(point.x * w, point.y * h)
                        } else {
                            path.lineTo(point.x * w, point.y * h)
                        }
                    }
                    path.close()
                    drawPath(path, color)
                }
                // Main (large) first, small on top of it.
                if (primaryFront) {
                    if (spec.frontShape == ClipShape.STAR) {
                        drawStar(spec.frontRect, Color(0xFFFF6B6B))
                    } else if (frontPoly != null) {
                        drawPoly(frontPoly, Color(0xFFFF6B6B))
                    } else {
                        drawRect(spec.frontRect, frontRadiusFraction, Color(0xFFFF6B6B))
                    }
                    if (spec.backShape == ClipShape.STAR) {
                        drawStar(spec.backRect, Color(0xFF7FB2FF))
                    } else if (backPoly != null) {
                        drawPoly(backPoly, Color(0xFF7FB2FF))
                    } else {
                        drawRect(spec.backRect, backRadiusFraction, Color(0xFF7FB2FF))
                    }
                } else {
                    if (spec.backShape == ClipShape.STAR) {
                        drawStar(spec.backRect, Color(0xFF7FB2FF))
                    } else if (backPoly != null) {
                        drawPoly(backPoly, Color(0xFF7FB2FF))
                    } else {
                        drawRect(spec.backRect, backRadiusFraction, Color(0xFF7FB2FF))
                    }
                    if (spec.frontShape == ClipShape.STAR) {
                        drawStar(spec.frontRect, Color(0xFFFF6B6B))
                    } else if (frontPoly != null) {
                        drawPoly(frontPoly, Color(0xFFFF6B6B))
                    } else {
                        drawRect(spec.frontRect, frontRadiusFraction, Color(0xFFFF6B6B))
                    }
                }
            }
            Box(
                modifier = Modifier
                    .offset(
                        x = (backCenter.x * thumbWidthDp - 9f).dp,
                        y = (backCenter.y * thumbHeightDp - 9f).dp
                    )
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.38f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Image,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            }
            Box(
                modifier = Modifier
                    .offset(
                        x = (frontCenter.x * thumbWidthDp - 9f).dp,
                        y = (frontCenter.y * thumbHeightDp - 9f).dp
                    )
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.38f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Face,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

private fun extractFirstFrame(file: File): android.graphics.Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(file.absolutePath)
        retriever.getFrameAtTime(0)
    } catch (e: Exception) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}

private fun formatElapsed(ms: Long): String {
    val totalSeconds = (ms / 1000).toInt()
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

private fun saveToGallery(context: Context, file: File): Boolean {
    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
        .format(Date())
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, "SequentialDualCam_$timestamp.mp4")
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(
            MediaStore.Video.Media.RELATIVE_PATH,
            "${android.os.Environment.DIRECTORY_MOVIES}/SequentialDualCam"
        )
        put(MediaStore.Video.Media.IS_PENDING, 1)
    }
    var uri: Uri? = null
    return try {
        uri = context.contentResolver.insert(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values
        ) ?: return false
        val copied = context.contentResolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { input -> input.copyTo(out) }
        }
        if (copied == null) {
            context.contentResolver.delete(uri, null, null)
            return false
        }
        values.clear()
        values.put(MediaStore.Video.Media.IS_PENDING, 0)
        context.contentResolver.update(uri, values, null, null)
        true
    } catch (e: Exception) {
        uri?.let { runCatching { context.contentResolver.delete(it, null, null) } }
        false
    }
}

private fun shareVideo(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Dalintis video"))
}
