package com.ali.swipeclean

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import coil.Coil
import coil.ImageLoader
import coil.decode.ImageDecoderDecoder
import coil.decode.VideoFrameDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Media(
    val id: Long, val uri: Uri, val size: Long, val added: Long, val duration: Long,
    val name: String, val isVideo: Boolean, val isAudio: Boolean, val isGif: Boolean
)

private val byeLines = listOf("Bye bye 👋", "It's not you, it's your blur", "Ghosted 👻",
    "No second date", "Thank u, next", "Yeeted 🚀")
private val keepLines = listOf("It's a match 💚", "A keeper!", "Cute. Staying.", "Swipe approved ✨")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val bars = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        super.onCreate(savedInstanceState)
        Coil.setImageLoader(
            ImageLoader.Builder(this).components {
                add(VideoFrameDecoder.Factory())
                add(ImageDecoderDecoder.Factory())
            }.build()
        )
        setContent {
            SwipeTheme {
                Surface(Modifier.fillMaxSize(), color = C.bg, contentColor = C.ink) {
                    Box(Modifier.background(C.bg).systemBarsPadding()) { Gate() }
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

    if (granted) Cleaner() else WelcomeScreen { ask.launch(permissions) }
}

private fun loadMedia(context: Context): List<Media> {
    val out = mutableListOf<Media>()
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
                out.add(Media(
                    id, ContentUris.withAppendedId(base, id), c.getLong(1), c.getLong(2),
                    if (video || audio) c.getLong(5) else 0L, c.getString(3) ?: "Unnamed",
                    video, audio, c.getString(4) == "image/gif"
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

    var media by remember { mutableStateOf<List<Media>?>(null) }
    var kept by remember { mutableStateOf(read("kept")) }
    var marked by remember { mutableStateOf(read("marked")) }
    var history by remember { mutableStateOf(listOf<Long>()) }
    var combo by remember { mutableIntStateOf(0) }
    var line by remember { mutableStateOf("Left = delete, right = keep") }
    var reviewing by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf(listOf<Media>()) }
    var lastTrashed by remember { mutableStateOf(listOf<Uri>()) }
    var party by remember { mutableIntStateOf(0) }
    var reload by remember { mutableIntStateOf(0) }
    var filter by remember { mutableIntStateOf(0) }
    var command by remember { mutableStateOf<Pair<Long, Boolean>?>(null) }
    var playing by remember { mutableStateOf<Media?>(null) }
    // size text and item count of the batch just trashed
    var success by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var tutorial by remember { mutableStateOf(!prefs.getBoolean("tutorial_done", false)) }

    fun save() {
        prefs.edit()
            .putStringSet("kept", kept.map { it.toString() }.toSet())
            .putStringSet("marked", marked.map { it.toString() }.toSet())
            .apply()
    }

    LaunchedEffect(reload) {
        media = withContext(Dispatchers.IO) { loadMedia(context) }
    }

    val trash = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            marked = marked - pending.map { it.id }.toSet()
            history = emptyList()
            lastTrashed = pending.map { it.uri }
            success = Formatter.formatFileSize(context, pending.sumOf { it.size }) to pending.size
            line = "Nice and tidy ✨"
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
            success = null
            line = "Welcome back 🫶"
            reload++
        }
    }
    fun restoreBatch() {
        val request = MediaStore.createTrashRequest(context.contentResolver, lastTrashed, false)
        restore.launch(IntentSenderRequest.Builder(request.intentSender).build())
    }

    val all = media
    if (all == null) {
        LoadingScreen()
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
    val doomedSize = Formatter.formatFileSize(context, doomed.sumOf { it.size })

    fun swipe(item: Media, delete: Boolean) {
        if (delete) {
            marked = marked + item.id
            combo++
            line = byeLines.random()
        } else {
            kept = kept + item.id
            combo = 0
            line = keepLines.random()
        }
        history = history + item.id
        command = null
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (delete && combo % 10 == 0) party++
        save()
    }

    fun undo() {
        val id = history.lastOrNull() ?: return
        history = history.dropLast(1)
        kept = kept - id
        marked = marked - id
        command = null
        combo = 0
        line = "Rewind ⏪"
        save()
    }

    Box(Modifier.fillMaxSize()) {
        val done = success
        when {
            done != null -> {
                BackHandler { success = null }
                SuccessScreen(done.first, done.second, lastTrashed.isNotEmpty(),
                    onContinue = { success = null }, onRestore = { restoreBatch() })
            }
            reviewing -> {
                BackHandler { reviewing = false }
                ReviewScreen(
                    doomed, doomedSize,
                    onBack = { reviewing = false },
                    onRescue = {
                        marked = marked - it.id
                        kept = kept + it.id
                        save()
                    },
                    onTrash = {
                        pending = doomed.take(500)
                        val request = MediaStore.createTrashRequest(
                            context.contentResolver, pending.map { it.uri }, true
                        )
                        trash.launch(IntentSenderRequest.Builder(request.intentSender).build())
                    }
                )
            }
            else -> SwipeScreen(
                queue = queue, total = shown.size, marked = doomed.size, markedSize = doomedSize,
                combo = combo, line = line, filter = filter, command = command,
                canUndo = history.isNotEmpty(), canRestore = lastTrashed.isNotEmpty(),
                onFilter = { filter = it; command = null },
                onReview = { reviewing = true },
                onHelp = { tutorial = true },
                onSwipe = { item, delete -> swipe(item, delete) },
                onButton = { delete -> queue.firstOrNull()?.let { command = it.id to delete } },
                onUndo = { undo() },
                onPlay = { playing = it },
                onRestore = { restoreBatch() },
                onRescan = { reload++ }
            )
        }
        if (party > 0) key(party) { Confetti() }
        if (tutorial) Tutorial {
            tutorial = false
            prefs.edit().putBoolean("tutorial_done", true).apply()
        }
    }

    playing?.let { item ->
        PlayerScreen(item, onClose = { playing = null }) { delete ->
            playing = null
            command = item.id to delete
        }
    }
}
