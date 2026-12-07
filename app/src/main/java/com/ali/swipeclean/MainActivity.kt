package com.ali.swipeclean

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.Coil
import coil.ImageLoader
import coil.decode.VideoFrameDecoder
import coil.decode.ImageDecoderDecoder
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.random.Random

data class Photo(
    val id: Long, val uri: Uri, val size: Long,
    val added: Long, val isVideo: Boolean, val duration: Long,
    val name: String, val isAudio: Boolean, val isGif: Boolean
)

private val Red = Color(0xFFFF4D6D)
private val Green = Color(0xFF2ED573)
private val Gold = Color(0xFFFFD32A)
private val Violet = Color(0xFF7C4DFF)
private val Night = Brush.verticalGradient(listOf(Color(0xFF24143F), Color(0xFF0D0B14)))

private val byeLines = listOf("Bye bye 👋", "It's not you, it's your blur", "Ghosted 👻",
    "No second date", "Thank u, next", "Yeeted 🚀")
private val keepLines = listOf("It's a match 💚", "A keeper!", "Cute. Staying.", "Swipe approved ✨")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Coil.setImageLoader(
            ImageLoader.Builder(this).components {
                add(VideoFrameDecoder.Factory())
                add(ImageDecoderDecoder.Factory())
            }.build()
        )
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Violet, onPrimary = Color.White)) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF0D0B14), contentColor = Color.White) {
                    Box(Modifier.background(Night).systemBarsPadding()) { Gate() }
                }
            }
        }
    }
}

private val permissions = arrayOf(
    Manifest.permission.READ_MEDIA_IMAGES,
    Manifest.permission.READ_MEDIA_VIDEO,
    Manifest.permission.READ_MEDIA_AUDIO,
    "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"
)

private fun hasAccess(c: Context): Boolean {
    fun ok(p: String) = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    return (ok(permissions[0]) && ok(permissions[1])) || ok(permissions[3])
}

@Composable
fun Gate() {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasAccess(context)) }
    val ask = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted = hasAccess(context) }

    if (granted) Cleaner() else Column(
        Modifier.fillMaxSize().padding(32.dp),
        Arrangement.Center, Alignment.CenterHorizontally
    ) {
        Text("🔥", fontSize = 72.sp)
        Text("SwipeClean", fontSize = 36.sp, fontWeight = FontWeight.Black)
        Text("Date your gallery. Dump what you don't love.", Modifier.padding(12.dp), textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Text("👈  Swipe left to delete\n👉  Swipe right to keep\n▶️  Tap a video or audio to play it", lineHeight = 30.sp)
        Spacer(Modifier.height(32.dp))
        Button(onClick = { ask.launch(permissions) }, Modifier.fillMaxWidth().height(56.dp)) {
            Text("Let's start", fontSize = 18.sp)
        }
    }
}

private fun loadPhotos(context: Context): List<Photo> {
    val out = mutableListOf<Photo>()
    fun load(base: Uri, video: Boolean, audio: Boolean) {
        val columns = mutableListOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE
        )
        if (video || audio) columns.add(MediaStore.MediaColumns.DURATION)
        context.contentResolver.query(base, columns.toTypedArray(), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                out.add(Photo(
                    id, ContentUris.withAppendedId(base, id), c.getLong(1), c.getLong(2),
                    video, if (video || audio) c.getLong(5) else 0L,
                    c.getString(3) ?: "Unnamed", audio, c.getString(4) == "image/gif"
                ))
            }
        }
    }
    load(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, video = false, audio = false)
    load(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, video = true, audio = false)
    load(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, video = false, audio = true)
    return out.sortedByDescending { it.added }
}

@Composable
fun Cleaner() {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val prefs = remember { context.getSharedPreferences("swipes", Context.MODE_PRIVATE) }
    fun read(key: String) = prefs.getStringSet(key, emptySet())!!.map { it.toLong() }.toSet()

    var photos by remember { mutableStateOf<List<Photo>?>(null) }
    var kept by remember { mutableStateOf(read("kept")) }
    var marked by remember { mutableStateOf(read("marked")) }
    var history by remember { mutableStateOf(listOf<Long>()) }
    var combo by remember { mutableIntStateOf(0) }
    var line by remember { mutableStateOf("Left = delete, right = keep") }
    var reviewing by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf(listOf<Photo>()) }
    var lastTrashed by remember { mutableStateOf(listOf<Uri>()) }
    var party by remember { mutableIntStateOf(0) }
    var reload by remember { mutableIntStateOf(0) }
    var filter by remember { mutableIntStateOf(0) }
    var command by remember { mutableStateOf<Pair<Long, Boolean>?>(null) }
    var playing by remember { mutableStateOf<Photo?>(null) }
    var celebration by remember { mutableStateOf<String?>(null) }

    fun save() {
        prefs.edit()
            .putStringSet("kept", kept.map { it.toString() }.toSet())
            .putStringSet("marked", marked.map { it.toString() }.toSet())
            .apply()
    }

    LaunchedEffect(reload) {
        photos = withContext(Dispatchers.IO) { loadPhotos(context) }
    }

    val trash = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            marked = marked - pending.map { it.id }.toSet()
            history = emptyList()
            lastTrashed = pending.map { it.uri }
            val freed = Formatter.formatFileSize(context, pending.sumOf { it.size })
            line = "Nice and tidy ✨"
            celebration = "${pending.size} items • $freed moved to trash"
            save()
            party++
            reviewing = false
            reload++
        }
    }
    val restore = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            lastTrashed = emptyList()
            line = "Welcome back 🫶"
            reload++
        }
    }

    val all = photos
    if (all == null) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val shown = all.filter {
        when (filter) {
            1 -> !it.isVideo && !it.isAudio && !it.isGif
            2 -> it.isVideo
            3 -> it.isGif
            4 -> it.isAudio
            else -> true
        }
    }
    val queue = shown.filter { it.id !in kept && it.id !in marked }
    val doomed = all.filter { it.id in marked }
    val size = Formatter.formatFileSize(context, doomed.sumOf { it.size })
    val rank = when {
        doomed.size >= 100 -> "👑 Declutter Legend"
        doomed.size >= 50 -> "🥷 Gallery Ninja"
        doomed.size >= 20 -> "🧹 Serial Cleaner"
        else -> "🐣 Rookie"
    }

    fun swipe(photo: Photo, delete: Boolean) {
        if (delete) {
            marked = marked + photo.id
            combo++
            line = byeLines.random()
        } else {
            kept = kept + photo.id
            combo = 0
            line = keepLines.random()
        }
        history = history + photo.id
        command = null
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (delete && combo % 10 == 0) party++
        save()
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (reviewing) {
                BackHandler { reviewing = false }
                Text("Last chance 👀", fontSize = 26.sp, fontWeight = FontWeight.Black)
                Text("Tap anything you want to rescue", color = Color.LightGray)
                LazyVerticalGrid(GridCells.Fixed(3), Modifier.weight(1f).padding(vertical = 12.dp)) {
                    items(doomed, key = { it.id }) { p ->
                        Box(
                            Modifier.aspectRatio(1f).padding(3.dp).clip(RoundedCornerShape(14.dp)).clickable {
                                marked = marked - p.id
                                kept = kept + p.id
                                save()
                            }
                        ) {
                            if (p.isAudio) Box(Modifier.fillMaxSize().background(Color(0xFF1B1726)).padding(6.dp), Alignment.Center) {
                                Text("🎵\n${p.name}", textAlign = TextAlign.Center, fontSize = 11.sp, maxLines = 3)
                            } else AsyncImage(p.uri, "Tap to rescue", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            if (p.isVideo) Text("▶ ${DateUtils.formatElapsedTime(p.duration / 1000)}",
                                Modifier.align(Alignment.BottomStart).background(Color.Black.copy(alpha = 0.6f)).padding(4.dp),
                                fontSize = 12.sp)
                        }
                    }
                }
                Button(
                    enabled = doomed.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Red),
                    onClick = {
                        pending = doomed.take(500)
                        val request = MediaStore.createTrashRequest(
                            context.contentResolver, pending.map { it.uri }, true
                        )
                        trash.launch(IntentSenderRequest.Builder(request.intentSender).build())
                    }
                ) { Text("🗑️ Trash ${minOf(doomed.size, 500)} items", fontSize = 18.sp) }
                TextButton(onClick = { reviewing = false }) { Text("Back to swiping") }
            } else {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Column {
                        Text("SwipeClean", fontSize = 24.sp, fontWeight = FontWeight.Black)
                        Text(rank, color = Gold, fontSize = 14.sp)
                    }
                    Button(enabled = doomed.isNotEmpty(), onClick = { reviewing = true }) {
                        Text("🗑️ ${doomed.size} • $size")
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    listOf("All", "Photos", "Videos", "GIFs", "Audio").forEachIndexed { i, label ->
                        FilterChip(selected = filter == i, onClick = { filter = i; command = null }, label = { Text(label) })
                    }
                }
                LinearProgressIndicator(
                    progress = { if (shown.isEmpty()) 0f else 1f - queue.size.toFloat() / shown.size },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.SpaceBetween) {
                    Text(line, Modifier.weight(1f))
                    Text(if (combo > 1) "🔥 x$combo" else "${queue.size} left", fontWeight = FontWeight.Bold)
                }

                Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                    if (queue.isEmpty()) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("🏆", fontSize = 72.sp)
                            Text("All caught up!", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Text("Nothing left to judge here.", color = Color.LightGray)
                        }
                    } else {
                        queue.getOrNull(1)?.let {
                            PhotoImage(it, Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 4.dp))
                        }
                        val top = queue.first()
                        key(top.id) {
                            SwipeCard(
                                top,
                                forced = command?.takeIf { it.first == top.id }?.second,
                                onTap = { if (top.isVideo || top.isAudio) playing = top }
                            ) { delete -> swipe(top, delete) }
                        }
                    }
                }

                Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(28.dp), Alignment.CenterVertically) {
                    RoundButton("✕", Red, 72, queue.isNotEmpty()) { command = queue.first().id to true }
                    RoundButton("↩", Gold, 52, history.isNotEmpty()) {
                        val id = history.last()
                        history = history.dropLast(1)
                        kept = kept - id
                        marked = marked - id
                        command = null
                        combo = 0
                        line = "Rewind ⏪"
                        save()
                    }
                    RoundButton("♥", Green, 72, queue.isNotEmpty()) { command = queue.first().id to false }
                }
                if (lastTrashed.isNotEmpty()) {
                    TextButton(onClick = {
                        val request = MediaStore.createTrashRequest(context.contentResolver, lastTrashed, false)
                        restore.launch(IntentSenderRequest.Builder(request.intentSender).build())
                    }) { Text("Restore last batch") }
                }
            }
        }
        if (party > 0) key(party) { Confetti() }
    }

    celebration?.let { message ->
        AlertDialog(
            onDismissRequest = { celebration = null },
            title = { Text("🎉 Boom! Cleaned.") },
            text = { Text("$message. Space frees up once the trash is emptied.") },
            confirmButton = { TextButton(onClick = { celebration = null }) { Text("Keep going") } }
        )
    }
    playing?.let { VideoPlayer(it) { playing = null } }
}

@Composable
fun RoundButton(symbol: String, color: Color, size: Int, enabled: Boolean, onClick: () -> Unit) {
    val tint = if (enabled) color else Color.Gray
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(tint.copy(alpha = 0.15f))
            .border(2.dp, tint, CircleShape).clickable(enabled = enabled, onClick = onClick),
        Alignment.Center
    ) { Text(symbol, color = tint, fontSize = (size * 0.42f).sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun VideoPlayer(video: Photo, onClose: () -> Unit) {
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
            if (video.isAudio) Text("🎵 ${video.name}",
                Modifier.align(Alignment.TopCenter).padding(top = 96.dp, start = 24.dp, end = 24.dp),
                color = Color.White, textAlign = TextAlign.Center)
            AndroidView(modifier = Modifier.fillMaxWidth(), factory = { context ->
                VideoView(context).apply {
                    val controls = MediaController(context)
                    controls.setAnchorView(this)
                    setMediaController(controls)
                    setVideoURI(video.uri)
                    setOnPreparedListener { start() }
                }
            })
            TextButton(onClick = onClose, Modifier.align(Alignment.TopEnd).padding(16.dp)) {
                Text("✕ Close", color = Color.White, fontSize = 18.sp)
            }
        }
    }
}

@Composable
fun PhotoImage(photo: Photo, modifier: Modifier) {
    if (photo.isAudio) Box(modifier.clip(RoundedCornerShape(28.dp)).background(Color(0xFF1B1726))) {
        Column(Modifier.align(Alignment.TopCenter).padding(top = 110.dp, start = 24.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text("🎵", fontSize = 72.sp)
            Text(photo.name, textAlign = TextAlign.Center, maxLines = 3)
        }
    } else AsyncImage(
        photo.uri, if (photo.isVideo) "Video" else "Photo",
        modifier.clip(RoundedCornerShape(28.dp)).background(Color(0xFF1B1726)),
        contentScale = ContentScale.Fit
    )
}

@Composable
fun SwipeCard(photo: Photo, forced: Boolean?, onTap: () -> Unit, onSwipe: (Boolean) -> Unit) {
    val context = LocalContext.current
    val x = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var done by remember { mutableStateOf(false) }
    var width by remember { mutableIntStateOf(1080) }

    suspend fun fly(delete: Boolean) {
        done = true
        x.animateTo(if (delete) -width * 1.5f else width * 1.5f, tween(280))
        onSwipe(delete)
    }

    LaunchedEffect(forced) {
        if (forced != null && !done) fly(forced)
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationX = x.value
                rotationZ = x.value / 50f
            }
            .pointerInput(Unit) { detectTapGestures { onTap() } }
            .pointerInput(Unit) {
                width = size.width
                detectDragGestures(
                    onDrag = { change, drag ->
                        change.consume()
                        if (!done) scope.launch { x.snapTo(x.value + drag.x) }
                    },
                    onDragCancel = { scope.launch { x.animateTo(0f, spring()) } },
                    onDragEnd = {
                        if (!done) scope.launch {
                            if (abs(x.value) > size.width * 0.3f) fly(x.value < 0)
                            else x.animateTo(0f, spring(dampingRatio = 0.5f))
                        }
                    }
                )
            }
    ) {
        PhotoImage(photo, Modifier.fillMaxSize())
        if (photo.isVideo || photo.isAudio) Box(
            Modifier.align(Alignment.Center).size(76.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
            Alignment.Center
        ) { Text("▶", color = Color.White, fontSize = 32.sp) }

        val date = DateUtils.formatDateTime(
            context, photo.added * 1000,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR
        )
        val length = if (photo.isVideo || photo.isAudio) "  •  ⏱ ${DateUtils.formatElapsedTime(photo.duration / 1000)}" else ""
        Text(
            "$date  •  ${Formatter.formatFileSize(context, photo.size)}$length",
            Modifier.align(Alignment.BottomCenter).padding(16.dp)
                .clip(CircleShape).background(Color.Black.copy(alpha = 0.65f))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            color = Color.White, fontSize = 14.sp
        )
        Stamp("NOPE 🗑️", Red, Modifier.align(Alignment.TopEnd)) { (-x.value / 250f).coerceIn(0f, 1f) }
        Stamp("KEEP 💚", Green, Modifier.align(Alignment.TopStart)) { (x.value / 250f).coerceIn(0f, 1f) }
    }
}

@Composable
fun Stamp(text: String, color: Color, modifier: Modifier, opacity: () -> Float) {
    Text(
        text,
        modifier
            .padding(24.dp)
            .graphicsLayer { alpha = opacity() }
            .border(4.dp, color, RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.5f))
            .padding(12.dp),
        color = color, fontSize = 28.sp, fontWeight = FontWeight.Black
    )
}

@Composable
fun Confetti() {
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(1600, easing = LinearEasing)) }
    val bits = remember { List(120) { Triple(Random.nextFloat(), Random.nextFloat(), Random.nextInt(4)) } }
    val colors = listOf(Red, Green, Color(0xFFFFD32A), Color(0xFF3DC1FF))
    if (t.value < 1f) Canvas(Modifier.fillMaxSize()) {
        bits.forEach { (bx, delay, c) ->
            val y = (t.value * 2f - delay) * size.height
            drawCircle(colors[c], 10f, Offset(bx * size.width, y))
        }
    }
}
