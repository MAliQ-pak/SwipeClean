package com.ali.swipeclean

import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.VideoView
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.random.Random

@Composable
private fun sizeOf(bytes: Long) = Formatter.formatFileSize(LocalContext.current, bytes)

@Composable
private fun dateOf(item: Media) = DateUtils.formatDateTime(
    LocalContext.current, item.added * 1000,
    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_ABBREV_MONTH
)

private fun clock(ms: Long) = DateUtils.formatElapsedTime(ms / 1000)

// ---------- 1. Welcome ----------

@Composable
fun WelcomeScreen(onAllow: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.size(64.dp).soft(cardShape).background(C.primary), Alignment.Center) {
                Icon(Icons.Rounded.Swipe, null, Modifier.size(34.dp), tint = C.white)
            }
            Text("SwipeClean", style = T.display)
            Text("Clear gigabytes of phone clutter in minutes, as easy as swiping.",
                style = T.bodyLg, color = C.variant, textAlign = TextAlign.Center)
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                SampleCard("🧾", "DELETE", "← Swipe left", C.delete, Modifier.width(144.dp).rotate(-6f))
                SampleCard("🐶", "KEEP", "Swipe right →", C.keep, Modifier.width(160.dp).rotate(6f))
            }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(C.low).padding(16.dp),
                Arrangement.spacedBy(12.dp)
            ) {
                Rule(Icons.Rounded.Delete, C.deleteBox, C.onDeleteBox,
                    "Swipe left to queue blurry shots, receipts and old clips for trash.")
                Rule(Icons.Rounded.Favorite, C.keepBox, C.onKeepBox,
                    "Swipe right to keep your favorites. Nothing is deleted until you confirm.")
            }
        }
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lock, null, Modifier.size(16.dp), tint = C.variant)
            Text("  100% on-device • No accounts • No uploads", style = T.labelSm, color = C.variant)
        }
        BigButton("Allow photos, videos & audio", onAllow, icon = Icons.Rounded.PermMedia)
    }
}

@Composable
private fun SampleCard(emoji: String, tag: String, caption: String, color: Color, modifier: Modifier) {
    Column(
        modifier.soft(RoundedCornerShape(24.dp)).background(C.white).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(mediaShape).background(C.container), Alignment.Center) {
            Text(emoji, fontSize = 52.sp)
            Pill(tag, color, C.white, Modifier.align(Alignment.TopStart).padding(6.dp))
        }
        Text(caption, Modifier.padding(top = 6.dp), style = T.labelSm, color = color)
    }
}

@Composable
private fun Rule(icon: ImageVector, bg: Color, fg: Color, text: String) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(bg), Alignment.Center) {
            Icon(icon, null, Modifier.size(18.dp), tint = fg)
        }
        Text(text, Modifier.weight(1f), style = T.body)
    }
}

// ---------- 2 & 3. Main swipe screen ----------

@Composable
fun SwipeScreen(
    queue: List<Media>, total: Int, marked: Int, markedSize: String, combo: Int, line: String,
    filter: Int, command: Pair<Long, Boolean>?, canUndo: Boolean, canRestore: Boolean,
    onFilter: (Int) -> Unit, onReview: () -> Unit, onHelp: () -> Unit,
    onSwipe: (Media, Boolean) -> Unit, onButton: (Boolean) -> Unit, onUndo: () -> Unit,
    onPlay: (Media) -> Unit, onRestore: () -> Unit, onRescan: () -> Unit
) {
    val ranks = listOf("Rookie", "Serial Cleaner", "Gallery Ninja", "Declutter Legend")
    val level = when {
        marked >= 100 -> 3
        marked >= 50 -> 2
        marked >= 20 -> 1
        else -> 0
    }
    Column(Modifier.fillMaxSize().padding(16.dp), Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Pill(ranks[level], C.soft, C.onSoft, icon = Icons.Rounded.MilitaryTech)
            if (combo > 1) Pill("${combo}x", C.streakBox, C.onStreakBox,
                Modifier.padding(start = 4.dp), Icons.Rounded.LocalFireDepartment)
            IconButton(onClick = onHelp) {
                Icon(Icons.AutoMirrored.Rounded.HelpOutline, "How it works", tint = C.variant)
            }
            Spacer(Modifier.weight(1f))
            Pill("$marked • $markedSize", C.deleteBox, C.onDeleteBox,
                Modifier.clip(CircleShape).clickable(enabled = marked > 0, onClick = onReview).padding(vertical = 4.dp),
                Icons.Rounded.DeleteSweep)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
            listOf("All", "Photos", "Videos", "GIFs", "Audio").forEachIndexed { i, label ->
                Box(
                    Modifier.clip(CircleShape).background(if (filter == i) C.primary else C.container)
                        .clickable { onFilter(i) }.heightIn(min = 40.dp).padding(horizontal = 16.dp),
                    Alignment.Center
                ) { Text(label, style = T.label, color = if (filter == i) C.white else C.ink) }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(
                if (level < 3) "${ranks[level]} → ${ranks[level + 1]}" else "Top rank reached",
                style = T.labelSm, color = C.variant
            )
            Text("${queue.size} left", style = T.monoSm)
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(C.high)) {
            val progress = if (total == 0) 1f else 1f - queue.size.toFloat() / total
            Box(Modifier.fillMaxHeight().fillMaxWidth(progress).clip(CircleShape).background(C.primary))
        }
        Text(line, Modifier.fillMaxWidth(), style = T.label, color = C.primary, textAlign = TextAlign.Center)

        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            if (queue.isEmpty()) EmptyState(onRescan) else {
                queue.getOrNull(1)?.let {
                    Box(Modifier.fillMaxSize().padding(horizontal = 16.dp).offset(y = 8.dp)
                        .clip(RoundedCornerShape(24.dp)).background(C.high))
                }
                val top = queue.first()
                key(top.id) {
                    SwipeCard(
                        top,
                        forced = command?.takeIf { it.first == top.id }?.second,
                        onTap = { if (top.isVideo || top.isAudio) onPlay(top) }
                    ) { delete -> onSwipe(top, delete) }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally), Alignment.CenterVertically
        ) {
            CircleButton(Icons.Rounded.Delete, "Delete", C.deleteBox, C.onDeleteBox, 64, queue.isNotEmpty()) { onButton(true) }
            CircleButton(Icons.AutoMirrored.Rounded.Undo, "Undo", C.white, C.ink, 48, canUndo, onUndo)
            CircleButton(Icons.Rounded.Favorite, "Keep", C.keepBox, C.onKeepBox, 64, queue.isNotEmpty()) { onButton(false) }
        }
        if (canRestore) TextButton(onClick = onRestore, Modifier.align(Alignment.CenterHorizontally)) {
            Text("Restore last batch", style = T.label)
        }
    }
}

// ---------- 4. Cards ----------

@Composable
private fun SwipeCard(item: Media, forced: Boolean?, onTap: () -> Unit, onSwipe: (Boolean) -> Unit) {
    val x = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var done by remember { mutableStateOf(false) }
    var width by remember { mutableIntStateOf(1080) }
    val side by remember { derivedStateOf { if (x.value < -60f) -1 else if (x.value > 60f) 1 else 0 } }

    suspend fun fly(delete: Boolean) {
        done = true
        x.animateTo(if (delete) -width * 1.5f else width * 1.5f, tween(260))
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
        Column(
            Modifier.fillMaxSize().soft(cardShape, 12).background(C.white).padding(8.dp),
            Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.weight(1f).fillMaxWidth().clip(mediaShape).background(C.low)) {
                if (item.isAudio) AudioArt(item) else {
                    AsyncImage(item.uri, item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    if (item.isVideo) Box(
                        Modifier.align(Alignment.Center).size(64.dp).soft(CircleShape).background(C.white),
                        Alignment.Center
                    ) { Icon(Icons.Rounded.PlayArrow, "Play", Modifier.size(34.dp), tint = C.ink) }
                }
                val tag = Modifier.align(Alignment.BottomStart).padding(8.dp)
                when {
                    item.isVideo -> Pill("VIDEO • ${clock(item.duration)}", C.primary, C.white, tag, textStyle = T.monoSm)
                    item.isAudio -> Pill("AUDIO • ${clock(item.duration)}", C.white, C.ink, tag, textStyle = T.monoSm)
                    item.isGif -> Pill("GIF", C.streakBox, C.onStreakBox, tag, textStyle = T.monoSm)
                    else -> Pill("PHOTO", C.white, C.ink, tag, textStyle = T.monoSm)
                }
            }
            val bg = when (side) { -1 -> C.deleteBox; 1 -> C.keepBox; else -> C.white }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(bg).padding(6.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(dateOf(item), style = T.title)
                    Text(item.name, style = T.monoSm, color = C.variant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Pill(sizeOf(item.size), C.container, C.ink, textStyle = T.mono)
            }
        }
        Stamp("DELETE", Icons.Rounded.Delete, C.delete, Modifier.align(Alignment.TopEnd), 12f) {
            (-x.value / 250f).coerceIn(0f, 1f)
        }
        Stamp("KEEP", Icons.Rounded.Favorite, C.keep, Modifier.align(Alignment.TopStart), -12f) {
            (x.value / 250f).coerceIn(0f, 1f)
        }
    }
}

@Composable
private fun AudioArt(item: Media) {
    Column(
        Modifier.fillMaxSize().background(C.soft).padding(16.dp),
        Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(64.dp).soft(CircleShape).background(C.primary), Alignment.Center) {
            Icon(Icons.Rounded.PlayArrow, "Play", Modifier.size(34.dp), tint = C.white)
        }
        Text(item.name, style = T.title, color = C.onSoft, textAlign = TextAlign.Center,
            maxLines = 3, overflow = TextOverflow.Ellipsis)
        // decorative bars, not the real waveform
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.white).padding(10.dp).height(36.dp),
            Arrangement.SpaceBetween, Alignment.CenterVertically
        ) {
            listOf(12, 24, 16, 28, 20, 32, 16, 24, 12, 28, 20, 16, 24, 12).forEachIndexed { i, h ->
                Box(Modifier.width(6.dp).height(h.dp).clip(CircleShape)
                    .background(if (i < 7) C.primary else C.outline))
            }
        }
    }
}

@Composable
private fun Stamp(
    text: String, icon: ImageVector, color: Color, modifier: Modifier,
    tilt: Float, opacity: () -> Float
) {
    Row(
        modifier.padding(24.dp).graphicsLayer { alpha = opacity(); rotationZ = tilt }
            .clip(CircleShape).background(color).padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = C.white)
        Text(text, style = T.headlineSm, color = C.white)
    }
}

// ---------- 5. Player ----------

@Composable
fun PlayerScreen(item: Media, onClose: () -> Unit, onDecide: (Boolean) -> Unit) {
    var view by remember { mutableStateOf<VideoView?>(null) }
    var playing by remember { mutableStateOf(true) }
    var position by remember { mutableIntStateOf(0) }
    val length = item.duration.toInt().coerceAtLeast(1)

    LaunchedEffect(Unit) {
        while (true) {
            view?.let { if (it.isPlaying) position = it.currentPosition }
            delay(200)
        }
    }

    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(C.dark).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(item.name, style = T.title, color = C.onDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${dateOf(item)} • ${sizeOf(item.size)}", style = T.monoSm, color = C.onDarkVariant)
                }
                CircleButton(Icons.Rounded.Close, "Close", C.darkHigh, C.onDark, 48, onClick = onClose)
            }
            Box(Modifier.weight(1f).fillMaxWidth().clip(cardShape).background(C.darkBox), Alignment.Center) {
                AndroidView(
                    modifier = if (item.isAudio) Modifier.size(1.dp) else Modifier,
                    factory = { context ->
                        VideoView(context).apply {
                            setVideoURI(item.uri)
                            setOnPreparedListener { start() }
                            setOnCompletionListener { playing = false; position = length }
                            view = this
                        }
                    }
                )
                if (item.isAudio) Icon(Icons.Rounded.GraphicEq, null, Modifier.size(96.dp), tint = C.darkPrimary)
            }
            Slider(
                value = position.toFloat().coerceIn(0f, length.toFloat()),
                onValueChange = { position = it.toInt(); view?.seekTo(it.toInt()) },
                valueRange = 0f..length.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = C.darkPrimary, activeTrackColor = C.darkPrimary, inactiveTrackColor = C.darkHigh
                )
            )
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(clock(position.toLong()), style = T.monoSm, color = C.onDarkVariant)
                CircleButton(
                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (playing) "Pause" else "Play", C.darkPrimary, C.onDarkPrimary, 56
                ) {
                    if (playing) view?.pause() else view?.start()
                    playing = !playing
                }
                Text(clock(item.duration), style = T.monoSm, color = C.onDarkVariant)
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
                BigButton("Delete", { onDecide(true) }, Modifier.weight(1f), Icons.Rounded.Delete, C.delete)
                BigButton("Keep", { onDecide(false) }, Modifier.weight(1f), Icons.Rounded.Favorite, C.keep)
            }
        }
    }
}

// ---------- 6. Review ----------

@Composable
fun ReviewScreen(
    items: List<Media>, totalSize: String,
    onBack: () -> Unit, onRescue: (Media) -> Unit, onTrash: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            CircleButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back to swiping", C.white, C.ink, 48, onClick = onBack)
            Column(Modifier.weight(1f)) {
                Text("Review trash", style = T.headline)
                Text("Tap any item to rescue it", style = T.body, color = C.variant)
            }
            Pill(totalSize, C.deleteBox, C.onDeleteBox, textStyle = T.monoSm)
        }
        LazyVerticalGrid(
            GridCells.Fixed(2), Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(items, key = { it.id }) { item ->
                Column(
                    Modifier.padding(2.dp).soft(mediaShape, 4).background(C.white)
                        .clickable { onRescue(item) }.padding(4.dp),
                    Arrangement.spacedBy(4.dp)
                ) {
                    Box(Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(10.dp)).background(C.soft)) {
                        if (item.isAudio) Column(
                            Modifier.fillMaxSize().padding(6.dp),
                            Arrangement.Bottom, Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Rounded.GraphicEq, null, tint = C.primary)
                            Text(item.name, style = T.labelSm, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        } else AsyncImage(item.uri, item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        Pill("Rescue", C.white, C.keep, Modifier.align(Alignment.TopEnd).padding(4.dp))
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.SpaceBetween) {
                        Text(sizeOf(item.size), style = T.monoSm, color = C.variant)
                        Icon(
                            when {
                                item.isVideo -> Icons.Rounded.Videocam
                                item.isAudio -> Icons.Rounded.AudioFile
                                item.isGif -> Icons.Rounded.Gif
                                else -> Icons.Rounded.Photo
                            }, null, Modifier.size(18.dp), tint = C.variant
                        )
                    }
                }
            }
        }
        val count = minOf(items.size, 500)
        BigButton("Move $count ${if (count == 1) "item" else "items"} to trash", onTrash,
            icon = Icons.Rounded.DeleteForever, bg = C.delete, enabled = count > 0)
    }
}

// ---------- 7. Success ----------

@Composable
fun SuccessScreen(size: String, count: Int, canRestore: Boolean, onContinue: () -> Unit, onRestore: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(48.dp))
            Box(Modifier.size(80.dp).soft(CircleShape).background(C.keepBox), Alignment.Center) {
                Icon(Icons.Rounded.Celebration, null, Modifier.size(40.dp), tint = C.onKeepBox)
            }
            Text("$size trashed!", style = T.display, textAlign = TextAlign.Center)
            Text("$count ${if (count == 1) "item" else "items"} moved to your phone trash.",
                style = T.bodyLg, color = C.variant, textAlign = TextAlign.Center)
            Column(
                Modifier.fillMaxWidth().clip(cardShape).background(C.low).padding(16.dp),
                Arrangement.spacedBy(12.dp)
            ) {
                Rule(Icons.Rounded.Info, C.soft, C.primary, "Storage frees up once your phone trash is emptied.")
                Rule(Icons.Rounded.CloudDone, C.keepBox, C.onKeepBox,
                    "Cloud backups are not deleted. Only the copies on this phone were moved.")
            }
        }
        BigButton("Keep swiping", onContinue)
        if (canRestore) {
            Spacer(Modifier.height(8.dp))
            BigButton("Restore last batch", onRestore, icon = Icons.Rounded.RestoreFromTrash, bg = C.high, fg = C.ink)
        }
    }
}

// ---------- 8. Empty ----------

@Composable
private fun EmptyState(onRescan: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(96.dp).soft(cardShape).background(C.soft), Alignment.Center) {
            Icon(Icons.Rounded.Verified, null, Modifier.size(52.dp), tint = C.primary)
        }
        Text("All caught up!", style = T.display)
        Text("Nothing left to review here. Your Pixel is looking clean.",
            style = T.bodyLg, color = C.variant, textAlign = TextAlign.Center)
        Pill("0 items left", C.container, C.ink, icon = Icons.Rounded.CheckCircle, textStyle = T.mono)
        BigButton("Scan for new media", onRescan)
    }
}

// ---------- 9. Loading ----------

@Composable
fun LoadingScreen() {
    val pulse by rememberInfiniteTransition(label = "loading").animateFloat(
        0.45f, 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "pulse"
    )
    @Composable
    fun block(w: Int, h: Int, color: Color = C.high) =
        Box(Modifier.size(w.dp, h.dp).alpha(pulse).clip(CircleShape).background(color))

    Column(Modifier.fillMaxSize().padding(16.dp), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { block(112, 32); block(96, 40) }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                block(64, 40, C.soft); block(80, 40); block(80, 40); block(64, 40)
            }
        }
        Column(
            Modifier.fillMaxWidth().soft(cardShape, 12).background(C.white).padding(8.dp),
            Arrangement.spacedBy(8.dp)
        ) {
            Column(
                Modifier.fillMaxWidth().height(320.dp).clip(mediaShape).background(C.low).padding(24.dp),
                Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally
            ) {
                Box(Modifier.size(64.dp).soft(CircleShape).background(C.primary), Alignment.Center) {
                    Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(30.dp), tint = C.white)
                }
                Text("Finding your media...", style = T.headlineSm)
                Text("Scanning photos, videos, GIFs & audio on your phone.",
                    style = T.body, color = C.variant, textAlign = TextAlign.Center)
            }
            Row(Modifier.fillMaxWidth().padding(4.dp), Arrangement.SpaceBetween) { block(112, 20); block(64, 20) }
        }
        Row(Modifier.alpha(0.5f), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
            block(64, 64); block(48, 48); block(64, 64)
        }
    }
}

// ---------- First-run tutorial ----------

private data class Step(val emoji: String, val title: String, val text: String, val move: Float, val color: Color)

@Composable
fun Tutorial(onDone: () -> Unit) {
    val steps = listOf(
        Step("👈", "Swipe left to delete", "It only goes into your review pile. Nothing is deleted yet.", -1f, C.delete),
        Step("👉", "Swipe right to keep", "Kept items won't show up again. The heart button does the same.", 1f, C.keep),
        Step("↩️", "Changed your mind?", "Tap Undo to bring back your last swipe. Tap a video or audio card to play it.", 0f, C.primary),
        Step("🗂️", "Pick what to clean", "Use the filters for photos, videos, GIFs or audio.", 0f, C.primary),
        Step("🗑️", "Review, then trash", "Tap the pink counter at the top right, rescue anything you want, then confirm. Cloud backups stay.", 0f, C.delete)
    )
    var index by remember { mutableIntStateOf(0) }
    val step = steps[index]
    BackHandlerCompat { if (index > 0) index-- else onDone() }

    val wave by rememberInfiniteTransition(label = "demo").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "wave"
    )
    Box(
        Modifier.fillMaxSize().background(C.ink.copy(alpha = 0.75f))
            .pointerInput(Unit) { detectTapGestures { } }
            .pointerInput(Unit) { detectDragGestures { change, _ -> change.consume() } }
            .padding(24.dp),
        Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth().clip(cardShape).background(C.bg)
                .verticalScroll(rememberScrollState()).padding(24.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally
        ) {
            Text("${index + 1} of ${steps.size}", style = T.monoSm, color = C.variant)
            Box(Modifier.fillMaxWidth().height(150.dp), Alignment.Center) {
                Box(
                    Modifier.size(110.dp, 130.dp).graphicsLayer {
                        translationX = step.move * wave * 70.dp.toPx()
                        rotationZ = step.move * wave * 10f
                        val s = if (step.move == 0f) 0.95f + wave * 0.08f else 1f
                        scaleX = s
                        scaleY = s
                    }.soft(cardShape).background(C.white),
                    Alignment.Center
                ) { Text(step.emoji, fontSize = 52.sp) }
            }
            Text(step.title, style = T.headline, color = step.color, textAlign = TextAlign.Center)
            Text(step.text, style = T.bodyLg, color = C.variant, textAlign = TextAlign.Center)
            BigButton(if (index == steps.lastIndex) "Start swiping" else "Next", {
                if (index == steps.lastIndex) onDone() else index++
            })
            if (index < steps.lastIndex) TextButton(onClick = onDone) { Text("Skip tutorial", style = T.label) }
        }
    }
}

@Composable
private fun BackHandlerCompat(onBack: () -> Unit) = androidx.activity.compose.BackHandler(onBack = onBack)

// ---------- Confetti ----------

@Composable
fun Confetti() {
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(1600, easing = LinearEasing)) }
    val bits = remember { List(120) { Triple(Random.nextFloat(), Random.nextFloat(), Random.nextInt(4)) } }
    val colors = listOf(C.primary, C.keep, C.streak, C.delete)
    if (t.value < 1f) Canvas(Modifier.fillMaxSize()) {
        bits.forEach { (bx, lag, c) ->
            val y = (t.value * 2f - lag) * size.height
            drawCircle(colors[c], 10f, Offset(bx * size.width, y))
        }
    }
}
