package com.rawr.camera.burst

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Bundle
import android.provider.MediaStore
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rawr.camera.i18n.tr
import com.rawr.camera.ui.CaptureTheme
import com.rawr.camera.ui.captureClickable
import com.rawr.camera.ui.captureColorSpec
import com.rawr.camera.ui.configurePeakDisplayMode
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.automirrored.rounded.ArrowBack
import com.rawr.camera.ui.icons.outlined.BurstMode
import com.rawr.camera.ui.icons.rounded.Movie
import com.rawr.camera.ui.pokeTouchRefreshBoost
import com.rawr.camera.video.RawVideoConversion
import com.rawr.camera.video.RawVideoConvertNative
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * Rawr 17U fork: the burst viewer (DRIVE on BURST; burst/BurstDrive). Lists the bursts (the *_BURST.rraw files in
 * Documents/Rawr RAW) and, since Dec 14, the RAW videos (the same .rraw; marked RAW VIDEO, deleted only after asking),
 * and, in one, shows every frame as a quick look decoded straight from the file (no file per
 * frame, nothing developed at capture): a strip of small pictures, the chosen frame larger, and SAVE DNG for the
 * chosen frame (into DCIM/Camera, compressed or not as Settings > Video's CinemaDNG option says). The quick look is
 * not a development: levels, white balance, the camera's matrix and a brightness for the screen.
 */
class BurstViewerActivity : ComponentActivity() {
    private data class Open(
        val clip: RawVideoConversion.Clip,
        val handle: Long,
        val frames: Int,
        val rotation: Int,
        val fps: Int
    )

    // One worker: the reader behind a handle is used by one thread at a time.
    private val worker = Executors.newSingleThreadExecutor()
    private var clips by mutableStateOf<List<RawVideoConversion.Clip>>(emptyList())
    private var open by mutableStateOf<Open?>(null)
    private var selected by mutableIntStateOf(0)
    private var large by mutableStateOf<Bitmap?>(null)
    private var busy by mutableStateOf("")
    // The merge's range: frames A to B (both in), set from the chosen frame.
    private var rangeA by mutableIntStateOf(0)
    private var rangeB by mutableIntStateOf(0)
    private var thumbMs = 0L
    private var thumbCount = 0
    private val small = mutableStateMapOf<Int, Bitmap>()
    private val covers = mutableStateMapOf<String, Bitmap>()
    private val asked = HashSet<Int>()
    @Volatile private var generation = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent { CaptureTheme { Screen() } }
        refresh()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        configurePeakDisplayMode()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        pokeTouchRefreshBoost(ev)
        return super.dispatchTouchEvent(ev)
    }

    override fun onResume() {
        super.onResume()
        configurePeakDisplayMode()
    }

    override fun onDestroy() {
        val current = open
        open = null
        ++generation
        worker.execute { current?.let { RawVideoConvertNative.nativeClose(it.handle) } }
        worker.shutdown()
        super.onDestroy()
    }

    private fun refresh() {
        worker.execute {
            // Rawr 17U fork (Paulo, Dec 14): the RAW videos too (the same .rraw), to look at and save single frames.
            val found = RawVideoConversion.clips(this)
            runOnUiThread { clips = found }
            found.take(40).forEach { clip ->
                if (covers.containsKey(clip.name)) return@forEach
                val bitmap = runCatching {
                    val handle = openHandle(clip) ?: return@runCatching null
                    try {
                        val info = JSONObject(RawVideoConvertNative.nativeInfo(handle.first))
                        bitmapOf(handle.first, 0, 3, info.optJSONObject("header")?.optInt("rotationDegrees") ?: 0)
                    } finally {
                        RawVideoConvertNative.nativeClose(handle.first)
                    }
                }.getOrNull()
                if (bitmap != null) runOnUiThread { covers[clip.name] = bitmap }
            }
        }
    }

    /** The reader's handle and its DNG count, set up as the CinemaDNG conversion sets it up. */
    private fun openHandle(clip: RawVideoConversion.Clip): Pair<Long, Int>? {
        val fd = contentResolver.openFileDescriptor(clip.uri, "r")?.detachFd() ?: return null
        val handle = RawVideoConvertNative.nativeOpen(fd)
        if (handle == 0L) return null
        val info = JSONObject(RawVideoConvertNative.nativeInfo(handle))
        val timeline = JSONObject(RawVideoConversion.setup(handle, info.optJSONObject("header") ?: JSONObject()))
        return handle to timeline.optInt("outputs", info.optInt("frames"))
    }

    private fun bitmapOf(handle: Long, index: Int, shift: Int, rotation: Int): Bitmap? {
        val data = RawVideoConvertNative.nativeThumbnail(handle, index, shift)
        if (data.size < 3) return null
        val w = data[0]
        val h = data[1]
        if (w <= 0 || h <= 0 || data.size < 2 + w * h) return null
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(data, 2, w, 0, 0, w, h)
        val turn = ((rotation % 360) + 360) % 360
        if (turn == 0) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, w, h, Matrix().apply { postRotate(turn.toFloat()) }, true)
    }

    private fun openBurst(clip: RawVideoConversion.Clip) {
        busy = "Opening"
        val mine = ++generation
        worker.execute {
            val result = runCatching {
                val handle = openHandle(clip) ?: return@runCatching null
                val header = JSONObject(RawVideoConvertNative.nativeInfo(handle.first)).optJSONObject("header") ?: JSONObject()
                Open(clip, handle.first, handle.second, header.optInt("rotationDegrees"), header.optInt("fps", 30))
            }.getOrNull()
            runOnUiThread {
                busy = ""
                if (result == null) {
                    Toast.makeText(this, tr("Could not open the burst"), Toast.LENGTH_LONG).show()
                } else if (mine != generation) {
                    worker.execute { RawVideoConvertNative.nativeClose(result.handle) }
                } else {
                    small.clear()
                    asked.clear()
                    large = null
                    selected = 0
                    rangeA = 0
                    rangeB = (result.frames - 1).coerceAtLeast(0)
                    open = result
                    select(0)
                }
            }
        }
    }

    private fun closeBurst() {
        val current = open ?: return
        open = null
        ++generation
        small.clear()
        asked.clear()
        large = null
        worker.execute { RawVideoConvertNative.nativeClose(current.handle) }
        refresh()
    }

    private fun select(index: Int) {
        val current = open ?: return
        selected = index
        val mine = generation
        worker.execute {
            if (mine != generation || selected != index) return@execute
            val bitmap = runCatching { bitmapOf(current.handle, index, 1, current.rotation) }.getOrNull()
            runOnUiThread { if (mine == generation && selected == index) large = bitmap }
        }
    }

    /** A RAW video (Settings > Video > Codec: RAW), not a burst. */
    private fun isVideo(clip: RawVideoConversion.Clip) = !clip.name.contains("_BURST")

    private fun askSmall(index: Int) {
        val current = open ?: return
        if (!asked.add(index)) return
        val mine = generation
        worker.execute {
            if (mine != generation) return@execute
            val began = android.os.SystemClock.uptimeMillis()
            val bitmap = runCatching { bitmapOf(current.handle, index, 3, current.rotation) }.getOrNull() ?: return@execute
            thumbMs += android.os.SystemClock.uptimeMillis() - began
            if (++thumbCount % 10 == 0) android.util.Log.i("RawrBurst", "BURST_THUMBS count=$thumbCount avgMs=${thumbMs / thumbCount}")
            runOnUiThread {
                if (mine != generation) return@runOnUiThread
                small[index] = bitmap
                // A RAW video can hold thousands of frames: keep the small pictures near this one (each ~0.8 MB),
                // the others are decoded again when the strip comes back to them.
                if (small.size > MAX_SMALL) {
                    small.keys.filter { kotlin.math.abs(it - index) > MAX_SMALL / 2 }.forEach {
                        small.remove(it)
                        asked.remove(it)
                    }
                }
            }
        }
    }

    private fun saveDng(index: Int) {
        val current = open ?: return
        if (busy.isNotEmpty()) return
        busy = "Saving"
        val mine = generation
        worker.execute {
            val name = current.clip.name.removeSuffix(".rraw") + "_" + (index + 1).toString().padStart(3, '0') + ".dng"
            val error = runCatching {
                if (mine != generation) return@runCatching "closed"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/x-adobe-dng")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Camera")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching "no file"
                val message = contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                    RawVideoConvertNative.nativeDng(current.handle, index, pfd.fd, RawVideoConversion.compressed(this))
                } ?: "no file"
                if (message.isEmpty()) {
                    contentResolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
                } else {
                    contentResolver.delete(uri, null, null)
                }
                message
            }.getOrElse { it.message ?: "failed" }
            android.util.Log.i("RawrBurst", "BURST_SAVE_DNG frame=${index + 1} name=$name error=$error")
            runOnUiThread {
                busy = ""
                Toast.makeText(
                    this,
                    if (error.isEmpty()) tr("Saved to DCIM/Camera") + ": $name" else tr("Could not save") + ": $error",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    /** Frames A to B merged into one DNG in DCIM/Camera: [combine] 3 = STACK (aligned average), 2 = TRAILS (lighten). */
    private fun merge(combine: Int) {
        val current = open ?: return
        if (busy.isNotEmpty()) return
        val first = minOf(rangeA, rangeB)
        val count = (maxOf(rangeA, rangeB) - first + 1).coerceAtMost(MAX_MERGE)
        if (count < 2) {
            Toast.makeText(this, tr("Set A and B on two different frames first"), Toast.LENGTH_LONG).show()
            return
        }
        busy = "Merging"
        val mine = generation
        worker.execute {
            val kind = if (combine == 2) "TRAILS" else "STACK"
            val name = current.clip.name.removeSuffix(".rraw") + "_${kind}_" + (first + 1).toString().padStart(3, '0') +
                "-" + (first + count).toString().padStart(3, '0') + ".dng"
            val began = android.os.SystemClock.uptimeMillis()
            var report = ""
            val error = runCatching {
                if (mine != generation) return@runCatching "closed"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/x-adobe-dng")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Camera")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching "no file"
                val answer = contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                    RawVideoConvertNative.nativeMerge(current.handle, first, count, combine, pfd.fd)
                } ?: "no file|"
                val message = answer.substringBefore('|')
                report = answer.substringAfter('|', "")
                if (message.isEmpty()) {
                    contentResolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
                } else {
                    contentResolver.delete(uri, null, null)
                }
                message
            }.getOrElse { it.message ?: "failed" }
            android.util.Log.i(
                "RawrBurst",
                "BURST_MERGE kind=$kind first=${first + 1} count=$count name=$name error=$error " +
                    "$report wallMs=${android.os.SystemClock.uptimeMillis() - began}"
            )
            runOnUiThread {
                busy = ""
                Toast.makeText(
                    this,
                    if (error.isEmpty()) tr("Saved to DCIM/Camera") + ": $name" else tr("Could not save") + ": $error",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun deleteBurst() {
        val current = open ?: return
        // A RAW video is a recording, not a set of test frames: ask first.
        if (isVideo(current.clip)) {
            android.app.AlertDialog.Builder(this)
                .setMessage(tr("Delete this RAW video?"))
                .setPositiveButton(tr("DELETE VIDEO")) { _, _ -> deleteNow(current) }
                .setNegativeButton(tr("BACK"), null)
                .show()
            return
        }
        deleteNow(current)
    }

    private fun deleteNow(current: Open) {
        if (open?.clip?.name != current.clip.name) return
        closeBurst()
        worker.execute {
            runCatching { contentResolver.delete(current.clip.uri, null, null) }
            android.util.Log.i("RawrBurst", "BURST_DELETED ${current.clip.name}")
            refresh()
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Screen() {
        val current = open
        BackHandler(enabled = current != null) { closeBurst() }
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            if (current == null) tr("Bursts") else "${current.frames} ${tr("frames")} · ${current.fps} fps",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        Box(
                            Modifier
                                .padding(start = 4.dp)
                                .size(48.dp)
                                .captureClickable(CircleShape, role = Role.Button, onClickLabel = tr("Back")) {
                                    if (current != null) closeBurst() else finish()
                                }
                                .testTag("burst_back"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = tr("Back"),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    },
                    actions = {
                        if (busy.isNotEmpty()) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                modifier = Modifier.padding(end = 12.dp)
                            ) {
                                Text(
                                    tr(busy),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            }
        ) { innerPadding ->
            Box(Modifier.fillMaxSize().padding(innerPadding)) {
                if (current == null) BurstList() else BurstFrames(current)
            }
        }
    }

    @Composable
    private fun BurstList() {
        if (clips.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                ) {
                    Column(
                        Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Outlined.BurstMode,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            tr("No bursts yet. In Photo, set DRIVE to BURST and tap the shutter."),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            return
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(clips, key = { it.name }) { clip ->
                val videoClip = isVideo(clip)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .captureClickable(RoundedCornerShape(20.dp), role = Role.Button) { openBurst(clip) }
                        .testTag("burst_clip_${clip.name}")
                ) {
                    Row(
                        Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(88.dp, 66.dp)
                        ) {
                            val cover = covers[clip.name]
                            if (cover != null) {
                                Image(
                                    cover.asImageBitmap(),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(
                                        if (videoClip) Icons.Rounded.Movie else Icons.Outlined.BurstMode,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                clip.name.removeSuffix(".rraw").removeSuffix("_BURST").removePrefix("RAWR_"),
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (videoClip) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                ) {
                                    Text(
                                        if (videoClip) tr("RAW VIDEO") else "BURST",
                                        color = if (videoClip) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    Text(
                                        "%.0f MB".format(java.util.Locale.ROOT, clip.bytes / 1e6),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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
    private fun BurstFrames(current: Open) {
        val rangeFirst = minOf(rangeA, rangeB)
        val rangeLast = maxOf(rangeA, rangeB)
        Column(
            Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val picture = large ?: small[selected]
                    if (picture != null) {
                        Image(
                            picture.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                    ) {
                        Text(
                            "${selected + 1} / ${current.frames}",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            val strip = rememberLazyListState()
            LazyRow(
                state = strip,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.height(74.dp)
            ) {
                items((0 until current.frames).toList(), key = { it }) { index ->
                    LaunchedEffect(index, current.handle) { askSmall(index) }
                    val isSelected = index == selected
                    val inRange = index in rangeFirst..rangeLast
                    val borderColor by animateColorAsState(
                        targetValue = when {
                            isSelected -> MaterialTheme.colorScheme.primary
                            inRange -> MaterialTheme.colorScheme.primaryContainer
                            else -> Color.Transparent
                        },
                        animationSpec = captureColorSpec(),
                        label = "thumbBorder_$index"
                    )
                    val placeholderColor by animateColorAsState(
                        targetValue = if (inRange) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        animationSpec = captureColorSpec(),
                        label = "thumbPlaceholder_$index"
                    )
                    Box(
                        Modifier
                            .size(96.dp, 72.dp)
                            .captureClickable(RoundedCornerShape(12.dp)) { select(index) }
                            .background(placeholderColor, RoundedCornerShape(12.dp))
                            .border(
                                width = if (isSelected) 2.5.dp else if (inRange) 1.5.dp else 0.dp,
                                color = borderColor,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .testTag("burst_thumb_$index")
                    ) {
                        small[index]?.let {
                            Image(
                                it.asImageBitmap(),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }
                        if (inRange && !isSelected) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.16f))
                            )
                        }
                    }
                }
            }
            // The merge: A and B mark the range on the chosen frame; STACK and TRAILS merge it.
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ActionPill("A ${rangeA + 1}", active = selected == rangeA, tag = "burst_range_a") { rangeA = selected }
                        ActionPill("B ${rangeB + 1}", active = selected == rangeB, tag = "burst_range_b") { rangeB = selected }
                        Spacer(Modifier.weight(1f))
                        ActionPill(tr("TRAILS"), tag = "burst_trails") { merge(2) }
                        ActionPill(tr("STACK"), accent = true, tag = "burst_stack") { merge(3) }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ActionPill("‹", tag = "burst_prev") { if (selected > 0) select(selected - 1) }
                        ActionPill("›", tag = "burst_next") { if (selected < current.frames - 1) select(selected + 1) }
                        Spacer(Modifier.weight(1f))
                        ActionPill(
                            tr(if (isVideo(current.clip)) "DELETE VIDEO" else "DELETE BURST"),
                            destructive = true,
                            tag = "burst_delete"
                        ) { deleteBurst() }
                        ActionPill(tr("SAVE DNG"), accent = true, tag = "burst_save_dng") { saveDng(selected) }
                    }
                }
            }
        }
    }

    @Composable
    private fun ActionPill(
        label: String,
        accent: Boolean = false,
        active: Boolean = false,
        destructive: Boolean = false,
        tag: String? = null,
        onClick: () -> Unit
    ) {
        val containerColor by animateColorAsState(
            targetValue = when {
                accent -> MaterialTheme.colorScheme.primaryContainer
                active -> MaterialTheme.colorScheme.secondaryContainer
                else -> MaterialTheme.colorScheme.surfaceContainerHigh
            },
            animationSpec = captureColorSpec(),
            label = "pillContainer"
        )
        val contentColor by animateColorAsState(
            targetValue = when {
                accent -> MaterialTheme.colorScheme.onPrimaryContainer
                destructive -> MaterialTheme.colorScheme.error
                active -> MaterialTheme.colorScheme.onSecondaryContainer
                else -> MaterialTheme.colorScheme.onSurface
            },
            animationSpec = captureColorSpec(),
            label = "pillContent"
        )
        val borderColor by animateColorAsState(
            targetValue = when {
                accent -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                destructive -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                active -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outlineVariant
            },
            animationSpec = captureColorSpec(),
            label = "pillBorder"
        )
        Surface(
            shape = CircleShape,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
                .height(40.dp)
                .captureClickable(CircleShape, role = Role.Button, onClick = onClick)
                .let { if (tag != null) it.testTag(tag) else it }
        ) {
            Box(
                Modifier.padding(horizontal = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = contentColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    companion object {
        /** Small pictures kept around the one being looked at. */
        private const val MAX_SMALL = 160

        /** Most frames in one merge (time, not memory: the stacker works in strips). */
        const val MAX_MERGE = 100

        fun open(context: Context) {
            context.startActivity(Intent(context, BurstViewerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
