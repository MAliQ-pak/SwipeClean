package com.ali.swipeclean

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.text.format.Formatter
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

data class Photo(val id: Long, val uri: Uri, val size: Long)

private val Red = Color(0xFFFF4D6D)
private val Green = Color(0xFF2ED573)

private val byeLines = listOf("Bye bye 👋", "It's not you, it's your blur", "Ghosted 👻",
    "No second date", "Thank u, next", "Yeeted 🚀")
private val keepLines = listOf("It's a match 💚", "A keeper!", "Cute. Staying.", "Swipe approved ✨")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.systemBarsPadding()) { Gate() }
                }
            }
        }
    }
}

private fun hasAccess(c: Context) = listOf(
    Manifest.permission.READ_MEDIA_IMAGES,
    "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"
).any { c.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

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
        Text("🔥 SwipeClean", fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Text("Your photos are waiting for a verdict.", Modifier.padding(16.dp), textAlign = TextAlign.Center)
        Button(onClick = {
            ask.launch(arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"
            ))
        }) { Text("Allow photo access") }
    }
}

private fun loadPhotos(context: Context): List<Photo> {
    val base = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val out = mutableListOf<Photo>()
    context.contentResolver.query(
        base,
        arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.SIZE),
        null, null,
        "${MediaStore.Images.Media.DATE_ADDED} DESC"
    )?.use { c ->
        while (c.moveToNext()) {
            val id = c.getLong(0)
            out.add(Photo(id, ContentUris.withAppendedId(base, id), c.getLong(1)))
        }
    }
    return out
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
            line = "🎉 ${pending.size} photos ($freed) sent to trash!"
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
    val queue = all.filter { it.id !in kept && it.id !in marked }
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
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (delete && combo % 10 == 0) party++
        save()
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (reviewing) {
                BackHandler { reviewing = false }
                Text("Last chance! Tap a photo to rescue it", fontWeight = FontWeight.Bold)
                LazyVerticalGrid(GridCells.Fixed(3), Modifier.weight(1f).padding(vertical = 12.dp)) {
                    items(doomed, key = { it.id }) { p ->
                        AsyncImage(
                            p.uri, "Tap to rescue",
                            Modifier.aspectRatio(1f).padding(2.dp).clickable {
                                marked = marked - p.id
                                kept = kept + p.id
                                save()
                            },
                            contentScale = ContentScale.Crop
                        )
                    }
                }
                Button(
                    enabled = doomed.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = Red),
                    onClick = {
                        pending = doomed.take(500)
                        val request = MediaStore.createTrashRequest(
                            context.contentResolver, pending.map { it.uri }, true
                        )
                        trash.launch(IntentSenderRequest.Builder(request.intentSender).build())
                    }
                ) { Text("🗑️ Trash ${minOf(doomed.size, 500)} photos") }
                TextButton(onClick = { reviewing = false }) { Text("Back to swiping") }
            } else {
                Text("$rank  •  🔥 Combo $combo", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("${doomed.size} marked • $size • ${queue.size} left")
                Text(line, Modifier.padding(8.dp), textAlign = TextAlign.Center)

                Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                    if (queue.isEmpty()) {
                        Text("✨ All done! No photos left to judge.", textAlign = TextAlign.Center)
                    } else {
                        queue.getOrNull(1)?.let { PhotoImage(it, Modifier.fillMaxSize().padding(14.dp)) }
                        val top = queue.first()
                        key(top.id) { SwipeCard(top) { delete -> swipe(top, delete) } }
                    }
                }

                Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        enabled = history.isNotEmpty(),
                        onClick = {
                            val id = history.last()
                            history = history.dropLast(1)
                            kept = kept - id
                            marked = marked - id
                            combo = 0
                            line = "Rewind ⏪"
                            save()
                        }
                    ) { Text("↩ Undo") }
                    Button(enabled = doomed.isNotEmpty(), onClick = { reviewing = true }) {
                        Text("Review (${doomed.size})")
                    }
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
}

@Composable
fun PhotoImage(photo: Photo, modifier: Modifier) {
    AsyncImage(
        photo.uri, "Photo",
        modifier.clip(RoundedCornerShape(24.dp)).background(Color(0xFF1E1E1E)),
        contentScale = ContentScale.Fit
    )
}

@Composable
fun SwipeCard(photo: Photo, onSwipe: (Boolean) -> Unit) {
    val x = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var done by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationX = x.value
                rotationZ = x.value / 50f
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDrag = { change, drag ->
                        change.consume()
                        if (!done) scope.launch { x.snapTo(x.value + drag.x) }
                    },
                    onDragCancel = { scope.launch { x.animateTo(0f, spring()) } },
                    onDragEnd = {
                        if (!done) scope.launch {
                            val limit = size.width * 0.3f
                            if (abs(x.value) > limit) {
                                done = true
                                val left = x.value < 0
                                x.animateTo(if (left) -size.width * 1.5f else size.width * 1.5f, tween(220))
                                onSwipe(left)
                            } else {
                                x.animateTo(0f, spring(dampingRatio = 0.5f))
                            }
                        }
                    }
                )
            }
    ) {
        PhotoImage(photo, Modifier.fillMaxSize())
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
            .border(4.dp, color, RoundedCornerShape(8.dp))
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
