package com.photoguide.app.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photoguide.app.Guides
import com.photoguide.app.MediaSaver
import com.photoguide.app.Prefs
import com.photoguide.app.SaveResult
import com.photoguide.app.ShotMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

private fun loadPreview(context: android.content.Context, uri: Uri, maxSide: Int): Bitmap? = try {
    val source = ImageDecoder.createSource(context.contentResolver, uri)
    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val longest = max(info.size.width, info.size.height)
        decoder.setTargetSampleSize(max(1, longest / maxSide))
    }
} catch (e: Exception) {
    null
}

@Composable
private fun TopRow(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    val pg = LocalPg.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTap(IconKind.BACK, pg.text, onClick = onBack)
        Spacer(Modifier.width(4.dp))
        Text(title, color = pg.text, fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun ReviewScreen(result: SaveResult?, processing: Int, onBack: () -> Unit, onDeleted: () -> Unit) {
    val pg = LocalPg.current
    val context = LocalContext.current
    var showStyled by remember(result) { mutableStateOf(result?.styled != null) }
    val uri = if (showStyled) result?.styled ?: result?.original else result?.original ?: result?.styled

    val bitmap by produceState<Bitmap?>(initialValue = null, uri) {
        value = if (uri == null) null else withContext(Dispatchers.IO) { loadPreview(context, uri, 2000) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(pg.bg)
            .systemBarsPadding()
    ) {
        TopRow("Last photo", onBack)
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(if (pg == DarkPg) Color.Black else Color(0xFFF4F4F4)),
            contentAlignment = Alignment.Center,
        ) {
            val b = bitmap
            when {
                result == null && processing > 0 -> Text("Saving your photo…", color = pg.subtle)
                result == null -> Text("No photos yet", color = pg.subtle)
                b != null -> Image(
                    bitmap = b.asImageBitmap(),
                    contentDescription = "Last photo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                else -> Text("Loading…", color = pg.subtle)
            }
            if (processing > 0 && result != null) {
                Text(
                    "Saving your newest photo…",
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.5f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        if (result?.original != null && result.styled != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                listOf(false to "Original", true to "With look").forEach { (styled, label) ->
                    Text(
                        label,
                        color = if (showStyled == styled) pg.text else pg.faint,
                        fontSize = 13.sp,
                        fontWeight = if (showStyled == styled) FontWeight.Medium else FontWeight.Normal,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { showStyled = styled }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
        }

        if (result != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp, horizontal = 40.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ActionButton(IconKind.SHARE, "Share") {
                    val u = uri ?: return@ActionButton
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "image/jpeg"
                        putExtra(Intent.EXTRA_STREAM, u)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, "Share photo"))
                }
                ActionButton(IconKind.GALLERY, "Gallery") {
                    val u = uri ?: return@ActionButton
                    val view = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(u, "image/jpeg")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    try {
                        context.startActivity(view)
                    } catch (_: Exception) {
                    }
                }
                ActionButton(IconKind.TRASH, "Delete") {
                    result.original?.let { MediaSaver.delete(context, it) }
                    result.styled?.let { MediaSaver.delete(context, it) }
                    onDeleted()
                }
            }
        }
    }
}

@Composable
private fun ActionButton(kind: IconKind, label: String, onClick: () -> Unit) {
    val pg = LocalPg.current
    Column(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LineIcon(kind, pg.text, size = 24.dp)
        Spacer(Modifier.height(4.dp))
        Text(label, color = pg.subtle, fontSize = 11.sp)
    }
}

@Composable
fun GuideScreen(onBack: () -> Unit) {
    val pg = LocalPg.current
    Column(
        Modifier
            .fillMaxSize()
            .background(pg.bg)
            .systemBarsPadding()
    ) {
        TopRow("Photo guide", onBack)
        LazyColumn(Modifier.fillMaxSize()) {
            items(ShotMode.entries) { mode ->
                Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) {
                    Text(mode.label, color = pg.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Text("Grid: ${mode.grid.label}", color = pg.subtle, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    Guides.tips[mode].orEmpty().forEach { tip ->
                        Row(Modifier.padding(vertical = 3.dp)) {
                            Text("•", color = pg.subtle, fontSize = 13.sp)
                            Spacer(Modifier.width(10.dp))
                            Text(tip, color = pg.text, fontSize = 13.sp, lineHeight = 19.sp)
                        }
                    }
                }
            }
            item {
                Text(
                    "Tips are based on photography guides from B&H Explora, Photography Mad, Digital Camera World, National Geographic and Android Central.",
                    color = pg.subtle,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(24.dp),
                )
            }
        }
    }
}

@Composable
fun SettingsScreen(prefs: Prefs, onBack: () -> Unit) {
    val pg = LocalPg.current
    Column(
        Modifier
            .fillMaxSize()
            .background(pg.bg)
            .systemBarsPadding()
    ) {
        TopRow("Settings", onBack)
        SettingRow("Show hints", "Live tips at the top of the camera", prefs.hintsOn) { prefs.hintsOn = it }
        SettingRow("Show level", "Level line and food bubble", prefs.levelOn) { prefs.levelOn = it }
        SettingRow(
            "Keep the original too",
            "When a look or touch-up is on, also save the clean photo",
            prefs.saveOriginal,
        ) { prefs.saveOriginal = it }
        SettingRow(
            "Use the phone's Night mode",
            "Only if your phone shares it with other apps",
            prefs.useNightExtension,
        ) { prefs.useNightExtension = it }
        SettingRow("Dark layout", "Same design, dark colours", prefs.darkLayout) { prefs.darkLayout = it }
        Spacer(Modifier.height(16.dp))
        Text(
            "Photos are saved to your gallery in Pictures/PhotoGuide.",
            color = pg.subtle,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}

@Composable
private fun SettingRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val pg = LocalPg.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = pg.text, fontSize = 15.sp)
            Text(sub, color = pg.subtle, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = pg.bg,
                checkedTrackColor = pg.text,
                uncheckedThumbColor = pg.subtle,
                uncheckedTrackColor = pg.faint.copy(alpha = 0.4f),
                uncheckedBorderColor = pg.faint,
            ),
        )
    }
}

@Composable
fun IntroScreen(onStart: () -> Unit) {
    val pg = LocalPg.current
    Column(
        Modifier
            .fillMaxSize()
            .background(pg.bg)
            .systemBarsPadding()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Photo Guide", color = pg.text, fontSize = 28.sp, fontWeight = FontWeight.Light)
        Spacer(Modifier.height(8.dp))
        Text("A camera that shows you how to take a better photo.", color = pg.subtle, fontSize = 14.sp)
        Spacer(Modifier.height(36.dp))
        Guides.intro.forEachIndexed { i, (title, body) ->
            Row(Modifier.padding(vertical = 10.dp)) {
                Text("${i + 1}", color = pg.faint, fontSize = 22.sp, fontWeight = FontWeight.Light)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(title, color = pg.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(body, color = pg.subtle, fontSize = 13.sp, lineHeight = 19.sp)
                }
            }
        }
        Spacer(Modifier.height(40.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(25.dp))
                .background(pg.text)
                .clickable(onClick = onStart),
            contentAlignment = Alignment.Center,
        ) {
            Text("Start", color = pg.bg, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun PermissionScreen(onAsk: () -> Unit) {
    val pg = LocalPg.current
    Column(
        Modifier
            .fillMaxSize()
            .background(pg.bg)
            .systemBarsPadding()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Photo Guide needs the camera to take photos.",
            color = pg.text,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Box(
            Modifier
                .height(46.dp)
                .clip(RoundedCornerShape(23.dp))
                .background(pg.text)
                .clickable(onClick = onAsk)
                .padding(horizontal = 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Allow camera", color = pg.bg, fontSize = 15.sp)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "If nothing happens, turn on Camera for Photo Guide in your phone's app settings.",
            color = pg.subtle,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
        )
    }
}
