package com.photoguide.app.ui

import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.OrientationEventListener
import android.view.Surface
import androidx.annotation.RequiresApi
import androidx.camera.view.PreviewView
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.photoguide.app.AspectOption
import com.photoguide.app.CameraEngine
import com.photoguide.app.CompositionCoach
import com.photoguide.app.FrameMapper
import com.photoguide.app.PoseCoach
import com.photoguide.app.PoseResult
import com.photoguide.app.PoseTemplate
import com.photoguide.app.EditSettings
import com.photoguide.app.FlashOption
import com.photoguide.app.FrameAnalyzer
import com.photoguide.app.FrameInfo
import com.photoguide.app.GridType
import com.photoguide.app.Guides
import com.photoguide.app.Hint
import com.photoguide.app.HintEngine
import com.photoguide.app.Look
import com.photoguide.app.Looks
import com.photoguide.app.MotionSensor
import com.photoguide.app.Panel
import com.photoguide.app.Prefs
import com.photoguide.app.ShotMode
import com.photoguide.app.TouchUp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@RequiresApi(Build.VERSION_CODES.S)
private fun lookEffect(look: Look, strength: Float): RenderEffect =
    android.graphics.RenderEffect.createColorFilterEffect(
        ColorMatrixColorFilter(Looks.matrix(look, strength))
    ).asComposeRenderEffect()

private fun squareThumb(src: Bitmap, sizePx: Int): Bitmap {
    val side = minOf(src.width, src.height)
    val x = (src.width - side) / 2
    val y = (src.height - side) / 2
    val cropped = Bitmap.createBitmap(src, x, y, side, side)
    val scaled = Bitmap.createScaledBitmap(cropped, sizePx, sizePx, true)
    if (cropped !== scaled && cropped !== src) cropped.recycle()
    return scaled
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(
    prefs: Prefs,
    processing: Int,
    hasLastShot: Boolean,
    onShot: (File, EditSettings) -> Unit,
    onOpenReview: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val pg = LocalPg.current
    val density = LocalDensity.current

    var mode by rememberSaveable { mutableStateOf(ShotMode.PORTRAIT) }
    var front by remember { mutableStateOf(false) }
    var aspect by rememberSaveable { mutableStateOf(AspectOption.R3_4) }
    var flash by rememberSaveable { mutableStateOf(FlashOption.OFF) }
    var timer by rememberSaveable { mutableIntStateOf(0) }
    var gridOverride by remember { mutableStateOf<GridType?>(null) }
    val grid = gridOverride ?: mode.grid
    var zoom by remember { mutableFloatStateOf(1f) }
    var exposure by remember { mutableFloatStateOf(0.5f) }
    var panel by remember { mutableStateOf(Panel.NONE) }
    var look by remember { mutableStateOf(Look.NATURAL) }
    var lookStrength by remember { mutableFloatStateOf(1f) }
    val touchUps = remember { mutableStateMapOf<TouchUp, Float>() }
    var selectedTouch by remember { mutableStateOf<TouchUp?>(null) }

    var frameInfo by remember { mutableStateOf(FrameInfo()) }
    var hint by remember { mutableStateOf<Hint?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var countdown by remember { mutableIntStateOf(0) }
    var capturing by remember { mutableStateOf(false) }
    var flashAnim by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showTips by remember { mutableStateOf(false) }
    var cameraReady by remember { mutableStateOf(false) }
    var nightActive by remember { mutableStateOf(false) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var thumbs by remember { mutableStateOf<Map<Look, ImageBitmap>>(emptyMap()) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var rotation by remember { mutableIntStateOf(Surface.ROTATION_0) }
    var pose by rememberSaveable { mutableStateOf(PoseTemplate.AUTO) }
    var poseScore by remember { mutableFloatStateOf(0f) }

    val boxAspect = if (boxSize.height > 0) boxSize.width.toFloat() / boxSize.height else aspect.ratio

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val engine = remember { CameraEngine(context) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val analyzer = remember { FrameAnalyzer { info -> mainHandler.post { frameInfo = info } } }
    val motionSensor = remember { MotionSensor(context) }
    val motion by motionSensor.state.collectAsState()

    LaunchedEffect(Unit) {
        try {
            engine.init()
            cameraReady = true
        } catch (e: Exception) {
            statusText = "Camera couldn't start"
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            engine.release()
            analyzer.close()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> motionSensor.start()
                Lifecycle.Event.ON_PAUSE -> motionSensor.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) motionSensor.start()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            motionSensor.stop()
        }
    }

    DisposableEffect(Unit) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                val r = when (orientation) {
                    in 45 until 135 -> Surface.ROTATION_270
                    in 135 until 225 -> Surface.ROTATION_180
                    in 225 until 315 -> Surface.ROTATION_90
                    else -> Surface.ROTATION_0
                }
                if (r != rotation) {
                    rotation = r
                    engine.setRotation(r)
                }
            }
        }
        listener.enable()
        onDispose { listener.disable() }
    }

    val poseActive = mode == ShotMode.PORTRAIT && pose != PoseTemplate.OFF
    val joints = remember(frameInfo, boxAspect) { PoseCoach.toJoints(frameInfo, boxAspect) }
    val templatePoints = if (!poseActive) null else if (pose == PoseTemplate.AUTO) {
        PoseCoach.autoTemplate(joints)?.points
    } else pose.points

    // Analyzer settings follow the mode.
    analyzer.detectFaces = mode.faces && prefs.hintsOn && !poseActive
    analyzer.detectPose = poseActive
    analyzer.detectObjects = prefs.hintsOn && (mode == ShotMode.FOOD || mode == ShotMode.PRODUCT)
    analyzer.detectHorizon = prefs.hintsOn && mode == ShotMode.LANDSCAPE
    analyzer.mirrored = front

    // When the mode changes: right camera, suggested look, reset zoom and brightness.
    LaunchedEffect(mode) {
        front = mode.front
        zoom = 1f
        exposure = 0.5f
        look = mode.suggestedLook
        lookStrength = 0.8f
        gridOverride = null
    }

    val wantNight = mode == ShotMode.NIGHT && prefs.useNightExtension
    LaunchedEffect(cameraReady, front, aspect, wantNight, boxSize) {
        if (!cameraReady || boxSize == IntSize.Zero) return@LaunchedEffect
        delay(60)
        previewView.post {
            try {
                val useFront = front && engine.hasFrontCamera()
                engine.bind(lifecycleOwner, previewView, useFront, aspect, analyzer, wantNight, flash, rotation)
                nightActive = engine.nightExtensionActive
                if (mode == ShotMode.NIGHT && !nightActive) exposure = engine.plusOneStopValue()
                engine.setZoom(zoom)
                engine.setExposure(exposure)
            } catch (e: Exception) {
                statusText = "Camera couldn't start. Close other camera apps"
            }
        }
    }
    LaunchedEffect(flash) { engine.setFlash(flash) }
    LaunchedEffect(zoom) { engine.setZoom(zoom) }
    LaunchedEffect(exposure) { engine.setExposure(exposure) }


    // Live thumbnails for the looks strip.
    LaunchedEffect(panel) {
        while (panel == Panel.LOOKS) {
            val frame = previewView.bitmap
            if (frame != null) {
                val small = squareThumb(frame, with(density) { 56.dp.roundToPx() })
                thumbs = Look.entries.associateWith { Looks.apply(small, it, 1f).asImageBitmap() }
                small.recycle()
                frame.recycle()
            }
            delay(1500)
        }
    }

    LaunchedEffect(flashAnim) {
        if (flashAnim) {
            delay(140)
            flashAnim = false
        }
    }
    LaunchedEffect(focusPoint) {
        if (focusPoint != null) {
            delay(1200)
            focusPoint = null
        }
    }

    fun shoot() {
        if (capturing) return
        scope.launch {
            capturing = true
            try {
                if (timer > 0) {
                    for (i in timer downTo 1) {
                        countdown = i
                        delay(1000)
                    }
                    countdown = 0
                }
                if (mode == ShotMode.NIGHT && !nightActive) {
                    statusText = "Hold still…"
                    val start = System.currentTimeMillis()
                    var steadySince = -1L
                    while (System.currentTimeMillis() - start < 3000) {
                        val now = System.currentTimeMillis()
                        if (motion.shake < 0.08f) {
                            if (steadySince < 0) steadySince = now
                            if (now - steadySince > 500) break
                        } else steadySince = -1L
                        delay(40)
                    }
                }
                if (nightActive) statusText = "Night mode. Hold still…"
                val file = File(context.cacheDir, "cap_${System.currentTimeMillis()}.jpg")
                engine.capture(file, front)
                flashAnim = true
                onShot(file, EditSettings(look, lookStrength, touchUps.toMap()))
            } catch (e: Exception) {
                statusText = "Couldn't take the photo. Try again"
                delay(1500)
            } finally {
                countdown = 0
                statusText = null
                capturing = false
            }
        }
    }

    // Refresh the hint a few times a second, so it doesn't flicker.
    // In Portrait with a pose outline, the pose coach gives the hint and can take the photo by itself.
    LaunchedEffect(Unit) {
        var matchedSince = 0L
        var lastAuto = 0L
        while (true) {
            val active = mode == ShotMode.PORTRAIT && pose != PoseTemplate.OFF
            if (active) {
                val j = PoseCoach.toJoints(frameInfo, boxAspect)
                val chosen = if (pose == PoseTemplate.AUTO) PoseCoach.autoTemplate(j) else pose
                val pts = chosen?.points
                val result = when {
                    frameInfo.brightness < 45f -> PoseResult(Hint("Too dark. Find more light, or try Night mode"), 0f, false)
                    pts == null -> PoseResult(Hint("Point the camera at the person"), 0f, false)
                    else -> PoseCoach.evaluate(pts, j, chosen?.label?.lowercase() ?: "person")
                }
                poseScore = result.score
                hint = result.hint
                val now = System.currentTimeMillis()
                if (result.matched) {
                    if (matchedSince == 0L) matchedSince = now
                    if (prefs.autoShootPose && !capturing && now - matchedSince > 900 && now - lastAuto > 4000) {
                        lastAuto = now
                        shoot()
                    }
                } else matchedSince = 0L
            } else {
                poseScore = 0f
                hint = if (prefs.hintsOn) {
                    HintEngine.hint(mode, frameInfo, motion, boxAspect, flash, nightActive)
                } else null
            }
            delay(if (active) 250L else 450L)
        }
    }

    val sliderValue: Float
    val sliderLabel: String
    val onSlider: (Float) -> Unit
    val touch = selectedTouch
    when {
        panel == Panel.LOOKS && look != Look.NATURAL -> {
            sliderValue = lookStrength
            sliderLabel = "${look.label} ${(lookStrength * 100).roundToInt()}%"
            onSlider = { lookStrength = it }
        }
        panel == Panel.TOUCH_UP && touch != null -> {
            val v = touchUps[touch] ?: 0f
            sliderValue = v
            sliderLabel = "${touch.label} ${(v * 100).roundToInt()}% · added when you shoot"
            onSlider = { touchUps[touch] = it }
        }
        else -> {
            sliderValue = exposure
            sliderLabel = "Brightness"
            onSlider = { exposure = it }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(pg.bg)
            .systemBarsPadding()
    ) {
        // ---------- Preview ----------
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.TopCenter,
        ) {
            // No fillMaxWidth here: aspectRatio alone picks full width when the photo fits,
            // and full height (narrower) when it doesn't, so nothing slides under the status bar.
            Box(
                Modifier
                    .aspectRatio(aspect.ratio)
                    .onSizeChanged { boxSize = it }
                    .clipToBounds()
                    .background(Color.Black)
            ) {
                val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && look != Look.NATURAL) {
                    remember(look, lookStrength) { lookEffect(look, lookStrength) }
                } else null
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { renderEffect = effect },
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = {
                                    front = !front
                                    zoom = 1f
                                },
                                onTap = { pos ->
                                    engine.focus(previewView, pos.x, pos.y)
                                    focusPoint = pos
                                },
                            )
                        }
                )
                GridOverlay(if (poseActive && gridOverride == null) GridType.NONE else grid)
                if (poseActive) {
                    templatePoints?.let { PoseOutline(it, matchColor(poseScore)) }
                    JointDots(joints)
                } else if (mode.faces && prefs.hintsOn) {
                    FaceBoxes(frameInfo, boxAspect)
                }
                if (prefs.hintsOn && mode == ShotMode.LANDSCAPE) {
                    HorizonOverlay(CompositionCoach.horizonInBox(frameInfo, boxAspect))
                }
                if (prefs.hintsOn && (mode == ShotMode.FOOD || mode == ShotMode.PRODUCT)) {
                    ObjectTargetOverlay(mode, CompositionCoach.objectInBox(frameInfo, boxAspect))
                }
                if (prefs.hintsOn && mode == ShotMode.SELFIE) {
                    val inside = frameInfo.faces.any {
                        CompositionCoach.faceInSelfieOval(FrameMapper.mapBox(it.box, frameInfo, boxAspect))
                    }
                    SelfieOvalOverlay(inside)
                }
                if (prefs.levelOn && mode.level) LevelLine(motion.tilt)
                if (prefs.levelOn && mode == ShotMode.FOOD) FoodBubble(motion)

                focusPoint?.let { fp ->
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(Color.White, 28.dp.toPx(), fp, style = Stroke(1.dp.toPx()))
                    }
                }

                // Soft shade behind the top icons so they stay visible on bright scenes.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent)))
                )
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(96.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.3f))))
                )

                // Top bar
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        IconTap(IconKind.DOTS, Color.White) { showMenu = true }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Flash: ${flash.label}") },
                                onClick = { flash = FlashOption.entries[(flash.ordinal + 1) % FlashOption.entries.size] },
                            )
                            DropdownMenuItem(
                                text = { Text("Timer: ${if (timer == 0) "Off" else "${timer}s"}") },
                                onClick = { timer = when (timer) { 0 -> 3; 3 -> 10; else -> 0 } },
                            )
                            DropdownMenuItem(
                                text = { Text("Grid: ${grid.label}") },
                                onClick = { gridOverride = GridType.entries[(grid.ordinal + 1) % GridType.entries.size] },
                            )
                            DropdownMenuItem(
                                text = { Text("Level: ${if (prefs.levelOn) "On" else "Off"}") },
                                onClick = { prefs.levelOn = !prefs.levelOn },
                            )
                            DropdownMenuItem(
                                text = { Text("Auto shoot when pose matches: ${if (prefs.autoShootPose) "On" else "Off"}") },
                                onClick = { prefs.autoShootPose = !prefs.autoShootPose },
                            )
                            DropdownMenuItem(
                                text = { Text("Tips for ${mode.label}") },
                                onClick = { showMenu = false; showTips = true },
                            )
                            DropdownMenuItem(
                                text = { Text("Photo guide") },
                                onClick = { showMenu = false; onOpenGuide() },
                            )
                            DropdownMenuItem(
                                text = { Text("Settings") },
                                onClick = { showMenu = false; onOpenSettings() },
                            )
                        }
                    }
                    if (!front) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            IconTap(
                                if (flash == FlashOption.OFF) IconKind.FLASH_OFF else IconKind.FLASH,
                                if (flash == FlashOption.ON) Color(0xFFFFE082) else Color.White,
                            ) {
                                flash = FlashOption.entries[(flash.ordinal + 1) % FlashOption.entries.size]
                            }
                            if (flash == FlashOption.AUTO) {
                                Text(
                                    "A",
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 4.dp, end = 4.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .clickable { aspect = AspectOption.entries[(aspect.ordinal + 1) % AspectOption.entries.size] }
                            .border(1.2.dp, Color.White, RoundedCornerShape(3.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(aspect.label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    }
                    Spacer(Modifier.width(28.dp))
                    Box(contentAlignment = Alignment.Center) {
                        IconTap(IconKind.GALLERY, if (hasLastShot) Color.White else Color.White.copy(alpha = 0.5f)) {
                            if (hasLastShot || processing > 0) onOpenReview()
                        }
                        if (processing > 0) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(30.dp),
                                color = Color.White,
                                strokeWidth = 1.2.dp,
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    IconTap(IconKind.FLIP, Color.White) {
                        front = !front
                        zoom = 1f
                    }
                }

                // Hint pill
                val pillText = statusText ?: hint?.text
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 60.dp, start = 24.dp, end = 24.dp)
                ) {
                    Crossfade(targetState = pillText, label = "hint") { text ->
                        if (text != null) {
                            Row(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.85f))
                                    .clickable { showTips = true }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (statusText == null && hint?.good == true) pg.good else Color(0xFFBDBDBD))
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(text, color = Color(0xFF222222), fontSize = 12.sp)
                            }
                        }
                    }
                }

                if (countdown > 0) {
                    Text(
                        "$countdown",
                        color = Color.White,
                        fontSize = 72.sp,
                        fontWeight = FontWeight.Light,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                // Slider + zoom
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 14.dp, bottom = 8.dp)
                ) {
                    Text(sliderLabel, color = Color.White.copy(alpha = 0.9f), fontSize = 11.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ThinSlider(sliderValue, onSlider, Color.White, Modifier.weight(1f))
                        Spacer(Modifier.width(12.dp))
                        if (!front) {
                            ZoomChip(zoom) { zoom = if (zoom < 1.5f) 2f else 1f }
                        } else {
                            Spacer(Modifier.size(34.dp))
                        }
                    }
                }

                if (flashAnim) {
                    Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.7f)))
                }
            }
        }

        // ---------- Bottom panel ----------
        Column(
            Modifier
                .fillMaxWidth()
                .background(pg.panel)
                .padding(top = 6.dp, bottom = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(80.dp),
                contentAlignment = Alignment.Center,
            ) {
                when (panel) {
                    Panel.TOUCH_UP -> TouchUpRow(
                        selected = selectedTouch,
                        values = touchUps,
                        onPick = { t ->
                            if (selectedTouch == t) {
                                touchUps[t] = 0f
                                selectedTouch = null
                            } else {
                                selectedTouch = t
                                if ((touchUps[t] ?: 0f) <= 0.01f) touchUps[t] = 0.5f
                            }
                        },
                    )
                    Panel.LOOKS -> LooksRow(
                        selected = look,
                        thumbs = thumbs,
                        onPick = {
                            look = it
                            if (lookStrength < 0.2f) lookStrength = 0.8f
                        },
                    )
                    Panel.NONE -> if (mode == ShotMode.PORTRAIT) {
                        PoseRow(pose) { pose = it }
                    } else Text(
                        Guides.tips[mode]?.firstOrNull() ?: "",
                        color = pg.subtle,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 36.dp),
                    )
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 44.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTap(IconKind.WAND, if (panel == Panel.TOUCH_UP) pg.text else pg.subtle, size = 26) {
                    panel = if (panel == Panel.TOUCH_UP) Panel.NONE else Panel.TOUCH_UP
                }
                Shutter(enabled = !capturing, pg = pg) { shoot() }
                IconTap(IconKind.LOOKS, if (panel == Panel.LOOKS) pg.text else pg.subtle, size = 26) {
                    panel = if (panel == Panel.LOOKS) Panel.NONE else Panel.LOOKS
                }
            }

            ModeTabs(mode, pg) { mode = it }
        }
    }

    if (showTips) {
        ModalBottomSheet(onDismissRequest = { showTips = false }) {
            TipsContent(mode, pg)
        }
    }
}

@Composable
fun IconTap(kind: IconKind, color: Color, size: Int = 22, onClick: () -> Unit) {
    Box(
        Modifier
            .size((size + 14).dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(kind, color, size = size.dp)
    }
}

@Composable
private fun ZoomChip(zoom: Float, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                Color.White,
                size.minDimension / 2f - 1.dp.toPx(),
                style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
            )
        }
        Text(if (zoom >= 1.5f) "2x" else "1x", color = Color.White, fontSize = 10.sp)
    }
}

@Composable
private fun Shutter(enabled: Boolean, pg: PgColors, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        Modifier
            .size(68.dp)
            .scale(if (pressed) 0.92f else 1f)
            .clip(CircleShape)
            .background(if (enabled) pg.shutter else pg.shutter.copy(alpha = 0.5f))
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(22.dp)
                .border(1.5.dp, pg.shutterRing, CircleShape)
        )
    }
}

@Composable
private fun ModeTabs(mode: ShotMode, pg: PgColors, onPick: (ShotMode) -> Unit) {
    val state = rememberLazyListState()
    val modes = ShotMode.entries
    LaunchedEffect(mode) {
        state.animateScrollToItem((mode.ordinal - 1).coerceAtLeast(0))
    }
    LazyRow(
        state = state,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 4.dp),
        contentPadding = PaddingValues(horizontal = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        itemsIndexed(modes) { _, m ->
            Text(
                m.label,
                color = if (m == mode) pg.text else pg.faint,
                fontSize = 13.sp,
                fontWeight = if (m == mode) FontWeight.Medium else FontWeight.Normal,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { onPick(m) }
                    .padding(horizontal = 2.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun TouchUpRow(selected: TouchUp?, values: Map<TouchUp, Float>, onPick: (TouchUp) -> Unit) {
    val pg = LocalPg.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        itemsIndexed(TouchUp.entries) { _, t ->
            val on = (values[t] ?: 0f) > 0.01f
            val color = if (t == selected) pg.text else pg.subtle
            Column(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onPick(t) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LineIcon(t.icon(), color, size = 24.dp)
                Spacer(Modifier.height(4.dp))
                Text(t.label, color = color, fontSize = 10.sp)
                Spacer(Modifier.height(3.dp))
                Box(
                    Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(if (on) pg.text else Color.Transparent)
                )
            }
        }
    }
}

@Composable
private fun LooksRow(selected: Look, thumbs: Map<Look, ImageBitmap>, onPick: (Look) -> Unit) {
    val pg = LocalPg.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(Look.entries) { _, l ->
            Column(
                Modifier.clickable { onPick(l) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .then(
                            if (l == selected) Modifier.border(1.5.dp, pg.text, RoundedCornerShape(3.dp))
                            else Modifier
                        )
                        .background(pg.faint.copy(alpha = 0.4f)),
                ) {
                    thumbs[l]?.let {
                        Image(
                            bitmap = it,
                            contentDescription = l.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(if (l == selected) 2.dp else 0.dp)
                                .clip(RoundedCornerShape(2.dp)),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(l.label, color = if (l == selected) pg.text else pg.subtle, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun PoseRow(selected: PoseTemplate, onPick: (PoseTemplate) -> Unit) {
    val pg = LocalPg.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(PoseTemplate.entries) { _, p ->
            val isSel = p == selected
            val color = if (isSel) pg.text else pg.subtle
            Column(
                Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { onPick(p) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .width(40.dp)
                        .height(52.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .border(if (isSel) 1.5.dp else 1.dp, if (isSel) pg.text else pg.faint.copy(alpha = 0.6f), RoundedCornerShape(3.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val pts = p.points
                    if (pts != null) {
                        PoseOutline(pts, color, Modifier.padding(4.dp), thumbnail = true)
                    } else {
                        Text(if (p == PoseTemplate.OFF) "Off" else "Auto", color = color, fontSize = 10.sp)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(p.label, color = color, fontSize = 10.sp)
            }
        }
    }
}

@Composable
fun TipsContent(mode: ShotMode, pg: PgColors) {
    Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 32.dp)) {
        Text("${mode.label} tips", color = pg.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(12.dp))
        Guides.tips[mode].orEmpty().forEach { tip ->
            Row(Modifier.padding(vertical = 5.dp)) {
                Text("•", color = pg.subtle, fontSize = 14.sp)
                Spacer(Modifier.width(10.dp))
                Text(tip, color = pg.text, fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
    }
}
