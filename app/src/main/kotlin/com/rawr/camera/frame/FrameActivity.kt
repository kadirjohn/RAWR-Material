package com.rawr.camera.frame

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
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
import com.rawr.camera.ui.captureCombinedClickable
import com.rawr.camera.ui.capturePanelContentTransform
import com.rawr.camera.ui.configurePeakDisplayMode
import com.rawr.camera.ui.expressiveSpatialSpring
import com.rawr.camera.ui.icons.Icons
import com.rawr.camera.ui.icons.automirrored.rounded.ArrowBack
import com.rawr.camera.ui.icons.rounded.Edit
import com.rawr.camera.ui.pokeTouchRefreshBoost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

// Rawr 17U fork: the Frames screen (photo frames, frame/PhotoFrame.kt). The designs are shown already drawn on the
// last photo taken; a tap uses one, a second tap opens its editor, where what the frame shows is chosen.

class FrameActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent { CaptureTheme { FrameScreen(onExit = ::finish) } }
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

    companion object {
        fun openIntent(context: Context): Intent = Intent(context, FrameActivity::class.java)
    }
}

private val CardShape = RoundedCornerShape(20.dp)
private val ControlShape = RoundedCornerShape(14.dp)

/** The picture the designs are shown on: small for the cards, large for the editor. */
private class Sample(val small: Bitmap, val large: Bitmap, val info: FrameInfo)

private fun fit(source: Bitmap, side: Int): Bitmap {
    val long = max(source.width, source.height)
    if (long <= side) return source
    val k = side.toFloat() / long
    return Bitmap.createScaledBitmap(source, max(1, (source.width * k).toInt()), max(1, (source.height * k).toInt()), true)
}

private fun latestPhoto(context: Context): Uri? = runCatching {
    val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val name = MediaStore.Images.Media.DISPLAY_NAME
    context.contentResolver.query(
        collection, arrayOf(MediaStore.Images.Media._ID),
        "$name LIKE ? AND $name NOT LIKE ? AND ${MediaStore.Images.Media.IS_PENDING} = 0",
        // Not a framed photo (named -FRAME, or _FRAME by the first test builds): a frame is shown on a bare one.
        arrayOf("RAWR_%.jpg", "%FRAME.jpg"),
        "${MediaStore.Images.Media.DATE_ADDED} DESC"
    )?.use { cursor -> if (cursor.moveToFirst()) Uri.withAppendedPath(collection, cursor.getLong(0).toString()) else null }
}.getOrNull()

private fun loadSample(context: Context): Sample {
    val look = runCatching { com.rawr.camera.ui.LookSheetState.label.uppercase() }.getOrDefault("")
    val photo = runCatching {
        val uri = latestPhoto(context) ?: return@runCatching null
        val resolver = context.contentResolver
        val exif = resolver.openInputStream(uri)?.use { ExifInterface(it) } ?: return@runCatching null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sampling = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sampling * 2) >= 1100) sampling *= 2
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sampling })
        } ?: return@runCatching null
        val turn = when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val upright = if (turn == 0f) decoded
            else Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(turn) }, true)
        upright to FrameInfo.read(exif, look)
    }.getOrNull()
    val picture = photo?.first ?: Bitmap.createBitmap(900, 1200, Bitmap.Config.ARGB_8888).also { blank ->
        // No photo yet: a plain sky-to-ground picture, so the designs still show.
        Canvas(blank).drawRect(0f, 0f, 900f, 1200f, Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, 1200f, intArrayOf(0xFF4F6F8F.toInt(), 0xFFB9C4CC.toInt(), 0xFF6B5A45.toInt()),
                floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        })
    }
    val info = photo?.second ?: FrameInfo.Sample.copy(look = look.ifEmpty { FrameInfo.Sample.look })
    return Sample(fit(picture, 340), fit(picture, 1000), info)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FrameScreen(onExit: () -> Unit) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(FrameStore.load(context)) }
    var editing by remember { mutableStateOf(false) }
    var sample by remember { mutableStateOf<Sample?>(null) }
    var logoRevision by remember { mutableIntStateOf(0) }
    val logos = remember(logoRevision) { FrameStore.logos(context) }
    val change: (FrameConfig) -> Unit = { next ->
        config = next
        FrameStore.save(context, next)
    }
    LaunchedEffect(Unit) { sample = withContext(Dispatchers.IO) { loadSample(context) } }
    BackHandler { if (editing) editing = false else onExit() }
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        tr(if (editing) "Edit frame" else "Frames"),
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
                                if (editing) editing = false else onExit()
                            }
                            .testTag("frame_back"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = tr("Back"),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = editing,
            transitionSpec = { capturePanelContentTransform() },
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            label = "frameMode"
        ) { isEditing ->
            if (isEditing) {
                FrameEditor(config, sample, logos, change) { logoRevision++ }
            } else {
                FrameChooser(config, sample, logos, change) { editing = true }
            }
        }
    }
}

@Composable
private fun FrameChooser(
    config: FrameConfig,
    sample: Sample?,
    logos: FrameLogos,
    change: (FrameConfig) -> Unit,
    edit: () -> Unit
) {
    val context = LocalContext.current
    // A card held down: that design on the last photo, large (Paulo, Dec 17: a card's text is small).
    var zoomed by remember { mutableStateOf<FrameConfig?>(null) }
    BackHandler(zoomed != null) { zoomed = null }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
            CardRow(
                title = "Photo frame",
                onRowClick = { change(config.copy(enabled = !config.enabled)) }
            ) {
                Toggle(config.enabled, "frame_enabled") { change(config.copy(enabled = it)) }
            }
            val groups = listOf("Text over the photo", "A strip added to the photo", "A margin all round")
            groups.forEachIndexed { group, title ->
                SectionLabel(title)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FrameStyle.entries.filter { it.group == group }.forEach { style ->
                        val chosen = config.enabled && config.style == style
                        val image = remember(sample, config, style, logos) {
                            sample?.let { FrameRenderer.preview(it.small, config.copy(style = style), it.info, logos).asImageBitmap() }
                        }
                        FramePreviewCard(
                            image = image,
                            label = style.label,
                            chosen = chosen,
                            tag = "frame_style_${style.id}",
                            onClick = { if (chosen) edit() else change(config.copy(style = style, enabled = true)) },
                            onLongClick = { zoomed = config.copy(style = style) }
                        )
                    }
                }
            }
            var presetRevision by remember { mutableIntStateOf(0) }
            val presets = remember(presetRevision) { FrameStore.presets(context) }
            if (presets.isNotEmpty()) {
                SectionLabel("My frames")
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    presets.forEachIndexed { index, preset ->
                        val chosen = config.enabled && config == preset
                        val image = remember(sample, preset, logos) {
                            sample?.let { FrameRenderer.preview(it.small, preset, it.info, logos).asImageBitmap() }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            FramePreviewCard(
                                image = image,
                                label = preset.style.label,
                                chosen = chosen,
                                tag = "frame_preset_${preset.style.id}_$index",
                                showLabel = false,
                                onClick = { if (chosen) edit() else change(preset) },
                                onLongClick = { zoomed = preset }
                            )
                            Chip("Delete", tag = "frame_preset_delete_$index") {
                                FrameStore.deletePreset(context, preset)
                                presetRevision++
                            }
                        }
                    }
                }
            }
            Note("Tap a frame to use it, tap it again to choose what it shows.")
            Note("Hold a frame to see it large.")
            Note("Frames are drawn on JPEGs of up to 50 MP: photos, merged HDR brackets, panoramas and what the Renderer develops. DNGs are never changed.")
            Spacer(Modifier.height(24.dp))
        }
        val shown = zoomed
        if (shown != null && sample != null) {
            val large = remember(shown, sample, logos) { FrameRenderer.preview(sample.large, shown, sample.info, logos).asImageBitmap() }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.96f))
                    .captureClickable(RoundedCornerShape(0.dp), pressedScale = 1f) { zoomed = null }
                    .systemBarsPadding()
                    .padding(16.dp)
                    .testTag("frame_zoom"),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    large,
                    contentDescription = shown.style.label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().clip(ControlShape)
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(title: String) {
    Text(
        tr(title).uppercase(),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelMedium,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(top = 18.dp, bottom = 10.dp, start = 4.dp)
    )
}

@Composable
private fun FramePreviewCard(
    image: androidx.compose.ui.graphics.ImageBitmap?,
    label: String,
    chosen: Boolean,
    tag: String,
    showLabel: Boolean = true,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val containerColor by animateColorAsState(
        targetValue = if (chosen) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = captureColorSpec(),
        label = "frameCardContainer"
    )
    val borderColor by animateColorAsState(
        targetValue = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = captureColorSpec(),
        label = "frameCardBorder"
    )
    val labelColor by animateColorAsState(
        targetValue = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = captureColorSpec(),
        label = "frameCardLabel"
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // The card takes the framed picture's own shape, upright or lying.
        val shape = if (image != null) image.width.toFloat() / image.height else 0.75f
        val cardHeight = if (shape > 1f) 132.dp else 196.dp
        val cardWidth = cardHeight * shape
        Surface(
            shape = CardShape,
            color = containerColor,
            border = BorderStroke(if (chosen) 2.dp else 1.dp, borderColor),
            modifier = Modifier
                .captureCombinedClickable(
                    shape = CardShape,
                    onClick = onClick,
                    onLongClick = onLongClick
                )
                .testTag(tag)
        ) {
            Box(
                Modifier.padding(6.dp).height(cardHeight).width(cardWidth).clip(ControlShape),
                contentAlignment = Alignment.Center
            ) {
                if (image != null) {
                    Image(
                        image,
                        contentDescription = label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (chosen) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Edit,
                                contentDescription = tr("Edit frame"),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
        if (showLabel) {
            Text(
                label,
                color = labelColor,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun FrameEditor(
    config: FrameConfig,
    sample: Sample?,
    logos: FrameLogos,
    change: (FrameConfig) -> Unit,
    logoChanged: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val image = remember(sample, config, logos) {
        sample?.let { FrameRenderer.preview(it.large, config, it.info, logos).asImageBitmap() }
    }
    val pickLogo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val picked = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return@runCatching false
                    FrameStore.logoFile(context).outputStream().use { fit(picked, 600).compress(Bitmap.CompressFormat.PNG, 100, it) }
                }.getOrDefault(false)
            }
            if (saved) {
                logoChanged()
                change(config.copy(logo = 2))
            }
        }
    }
    val over = config.style == FrameStyle.Overlay
    val info = sample?.info ?: FrameInfo.Sample
    Column(Modifier.fillMaxSize()) {
        Surface(
            shape = CardShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .height(292.dp)
                .padding(horizontal = 14.dp, vertical = 4.dp)
        ) {
            Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
                if (image != null) {
                    Image(
                        image,
                        contentDescription = tr("Edit frame"),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().clip(ControlShape)
                    )
                }
            }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Spacer(Modifier.height(4.dp))
            if (over) {
                CardRow("Position") { Segments(listOf("Top", "Middle", "Bottom"), config.position) { change(config.copy(position = it)) } }
                CardRow("Align") { Segments(listOf("Left", "Centre", "Right"), config.align) { change(config.copy(align = it)) } }
            }
            if (config.style != FrameStyle.BorderPlain) {
                CardRow("Size") { Segments(listOf("S", "M", "L"), config.size, translate = false) { change(config.copy(size = it)) } }
            }
            if (over || config.style == FrameStyle.Stamp) {
                CardRow("Colour") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FrameRenderer.Colours.forEachIndexed { index, colour ->
                            val selected = config.colour == index
                            val ringColor by animateColorAsState(
                                targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                animationSpec = captureColorSpec(),
                                label = "frameColourBorder_$index"
                            )
                            Box(
                                Modifier
                                    .size(28.dp)
                                    .captureClickable(CircleShape, role = Role.RadioButton) { change(config.copy(colour = index)) }
                                    .background(Color(colour), CircleShape)
                                    .border(if (selected) 2.5.dp else 1.dp, ringColor, CircleShape)
                                    .testTag("frame_colour_$index")
                            )
                        }
                    }
                }
            }
            CardRow("Model", config.modelLine, onRowClick = { change(config.copy(showModel = !config.showModel)) }) {
                Toggle(config.showModel, "frame_model") { change(config.copy(showModel = it)) }
            }
            CardRow("Lens parameters", info.lens, onRowClick = { change(config.copy(showLens = !config.showLens)) }) {
                Toggle(config.showLens, "frame_lens") { change(config.copy(showLens = it)) }
            }
            CardRow("Date and time", info.date, onRowClick = { change(config.copy(showDate = !config.showDate)) }) {
                Toggle(config.showDate, "frame_date") { change(config.copy(showDate = it)) }
            }
            CardRow("Look", info.look, onRowClick = { change(config.copy(showLook = !config.showLook)) }) {
                Toggle(config.showLook, "frame_look") { change(config.copy(showLook = it)) }
            }
            CardRow("Coordinates", info.place, onRowClick = { change(config.copy(showPlace = !config.showPlace)) }) {
                Toggle(config.showPlace, "frame_place") { change(config.copy(showPlace = it)) }
            }
            CardRow("Your text", onRowClick = { change(config.copy(showText = !config.showText)) }) {
                Toggle(config.showText, "frame_text") { change(config.copy(showText = it)) }
            }
            EditorGroupCard {
                Text(
                    tr("Model line"),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    tr("The first line. It starts as the phone's name; write what you like."),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Entry(config.modelLine, "frame_model_line") { change(config.copy(modelLine = it)) }
                Chip("Phone's name", tag = "frame_model_reset") { change(config.copy(modelLine = FrameStore.defaultModelLine())) }
            }
            EditorGroupCard {
                Text(
                    tr("Your text"),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium
                )
                Entry(config.userText, "frame_user_text") { change(config.copy(userText = it, showText = it.isNotBlank() || config.showText)) }
                Row(
                    Modifier.fillMaxWidth().padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(tr("Where"), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    // Picking where the text goes shows it (Paulo, Dec 18: with the Your text switch off, Above did nothing).
                    Segments(listOf("Above", "Below", "Replaces model"), config.textWhere) {
                        change(config.copy(textWhere = it, showText = config.userText.isNotBlank() || config.showText))
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(tr("Insert"), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("{date}", "{lens}", "{look}").forEach { token ->
                            Chip(token, translate = false) {
                                change(config.copy(userText = (config.userText + " " + token).trim(), showText = true))
                            }
                        }
                    }
                }
            }
            EditorGroupCard {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        tr("Logo"),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
                    // "Mine" with no image picked yet opens the picker.
                    Segments(listOf("Off", "Rawr", "Mine"), config.logo) {
                        if (it == 2 && logos.own == null) pickLogo.launch("image/*") else change(config.copy(logo = it))
                    }
                }
                Text(
                    tr("Rawr's mark in the text's colour, or an image of yours. A PNG with a clear background works best."),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Pick an image", tag = "frame_logo_pick") { pickLogo.launch("image/*") }
                    if (logos.own != null) {
                        Chip("Remove", tag = "frame_logo_remove") {
                            FrameStore.logoFile(context).delete()
                            logoChanged()
                            change(config.copy(logo = if (config.logo == 2) 0 else config.logo))
                        }
                    }
                }
            }
            CardRow("Keep the original too", onRowClick = { change(config.copy(keepOriginal = !config.keepOriginal)) }) {
                Toggle(config.keepOriginal, "frame_keep") { change(config.copy(keepOriginal = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Chip("Save as my frame", accent = true, tag = "frame_save_preset") {
                    FrameStore.savePreset(context, config)
                    android.widget.Toast.makeText(context, tr("Saved to My frames"), android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            Note(
                if (config.keepOriginal) "The framed photo is saved next to the original, with -FRAME in its name."
                else "The photo itself gets the frame; there is no copy without it."
            )
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun EditorGroupCard(content: @Composable () -> Unit) {
    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

@Composable
private fun CardRow(
    title: String,
    value: String = "",
    onRowClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit
) {
    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onRowClick != null) {
                    Modifier.captureClickable(CardShape, onClick = onRowClick)
                } else {
                    Modifier
                }
            )
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                tr(title),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                value,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                textAlign = TextAlign.End
            )
            trailing()
        }
    }
}

@Composable
private fun Toggle(on: Boolean, tag: String, change: (Boolean) -> Unit) {
    val trackColor by animateColorAsState(
        targetValue = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = captureColorSpec(),
        label = "toggleTrack"
    )
    val borderColor by animateColorAsState(
        targetValue = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = captureColorSpec(),
        label = "toggleBorder"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = captureColorSpec(),
        label = "toggleThumb"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (on) 22.dp else 0.dp,
        animationSpec = expressiveSpatialSpring(),
        label = "toggleThumbOffset"
    )
    Box(
        Modifier
            .size(50.dp, 28.dp)
            .captureClickable(CircleShape, role = Role.Switch) { change(!on) }
            .background(trackColor, CircleShape)
            .border(1.dp, borderColor, CircleShape)
            .padding(3.dp)
            .testTag(tag),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .offset(x = thumbOffset)
                .size(22.dp)
                .background(thumbColor, CircleShape)
        )
    }
}

@Composable
private fun Segments(labels: List<String>, selected: Int, translate: Boolean = true, pick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEachIndexed { index, label ->
            val on = index == selected
            val containerColor by animateColorAsState(
                targetValue = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                animationSpec = captureColorSpec(),
                label = "segmentContainer_$index"
            )
            val textColor by animateColorAsState(
                targetValue = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = captureColorSpec(),
                label = "segmentText_$index"
            )
            val borderColor by animateColorAsState(
                targetValue = if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant,
                animationSpec = captureColorSpec(),
                label = "segmentBorder_$index"
            )
            Surface(
                shape = ControlShape,
                color = containerColor,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.captureClickable(ControlShape, role = Role.Tab) { pick(index) }
            ) {
                Text(
                    (if (translate) tr(label) else label).uppercase(),
                    color = textColor,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                )
            }
        }
    }
}

@Composable
private fun Chip(
    label: String,
    translate: Boolean = true,
    accent: Boolean = false,
    tag: String? = null,
    tap: () -> Unit
) {
    val containerColor by animateColorAsState(
        targetValue = if (accent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = captureColorSpec(),
        label = "chipContainer"
    )
    val contentColor by animateColorAsState(
        targetValue = if (accent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        animationSpec = captureColorSpec(),
        label = "chipContent"
    )
    val borderColor by animateColorAsState(
        targetValue = if (accent) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = captureColorSpec(),
        label = "chipBorder"
    )
    Surface(
        shape = ControlShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .padding(top = 8.dp)
            .captureClickable(ControlShape, role = Role.Button, onClick = tap)
            .let { if (tag != null) it.testTag(tag) else it }
    ) {
        Text(
            if (translate) tr(label) else label,
            color = contentColor,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun Entry(value: String, tag: String, change: (String) -> Unit) {
    Surface(
        shape = ControlShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
    ) {
        BasicTextField(
            value = value,
            onValueChange = { change(it.take(60)) },
            singleLine = true,
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontFamily = FontFamily.Monospace),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp).testTag(tag)
        )
    }
}

@Composable
private fun Note(text: String) {
    Text(
        tr(text),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp)
    )
}
