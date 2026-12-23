package com.photoguide.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.photoguide.app.ui.CameraScreen
import com.photoguide.app.ui.GuideScreen
import com.photoguide.app.ui.IntroScreen
import com.photoguide.app.ui.PermissionScreen
import com.photoguide.app.ui.PhotoGuideTheme
import com.photoguide.app.ui.ReviewScreen
import com.photoguide.app.ui.SettingsScreen
import kotlinx.coroutines.launch
import java.io.File

private enum class Screen { INTRO, CAMERA, REVIEW, GUIDE, SETTINGS }

class MainActivity : ComponentActivity() {

    private var lastShot by mutableStateOf<SaveResult?>(null)
    private var processing by mutableIntStateOf(0)

    private fun applyBars(dark: Boolean) {
        if (dark) {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(Color.parseColor("#0E0E0E")),
                navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#0E0E0E")),
            )
        } else {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.light(Color.WHITE, Color.BLACK),
                navigationBarStyle = SystemBarStyle.light(Color.WHITE, Color.BLACK),
            )
        }
    }

    private fun handleShot(file: File, edits: EditSettings, prefs: Prefs) {
        processing++
        lifecycleScope.launch {
            try {
                lastShot = PhotoProcessor.process(this@MainActivity, file, edits, prefs.saveOriginal)
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "Couldn't save the photo", Toast.LENGTH_SHORT).show()
            } finally {
                file.delete()
                processing--
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        applyBars(prefs.darkLayout)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            LaunchedEffect(prefs.darkLayout) { applyBars(prefs.darkLayout) }

            PhotoGuideTheme(dark = prefs.darkLayout) {
                var screen by remember { mutableStateOf(if (prefs.introDone) Screen.CAMERA else Screen.INTRO) }
                var hasCamera by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                            PackageManager.PERMISSION_GRANTED
                    )
                }
                val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                    hasCamera = it
                }

                BackHandler(enabled = screen == Screen.REVIEW || screen == Screen.GUIDE || screen == Screen.SETTINGS) {
                    screen = Screen.CAMERA
                }

                when (screen) {
                    Screen.INTRO -> IntroScreen(onStart = {
                        prefs.introDone = true
                        screen = Screen.CAMERA
                    })
                    Screen.CAMERA -> {
                        if (!hasCamera) {
                            LaunchedEffect(Unit) { launcher.launch(Manifest.permission.CAMERA) }
                            PermissionScreen(onAsk = { launcher.launch(Manifest.permission.CAMERA) })
                        } else {
                            CameraScreen(
                                prefs = prefs,
                                processing = processing,
                                hasLastShot = lastShot != null,
                                onShot = { file, edits -> handleShot(file, edits, prefs) },
                                onOpenReview = { screen = Screen.REVIEW },
                                onOpenGuide = { screen = Screen.GUIDE },
                                onOpenSettings = { screen = Screen.SETTINGS },
                            )
                        }
                    }
                    Screen.REVIEW -> ReviewScreen(
                        result = lastShot,
                        processing = processing,
                        onBack = { screen = Screen.CAMERA },
                        onDeleted = {
                            lastShot = null
                            screen = Screen.CAMERA
                        },
                    )
                    Screen.GUIDE -> GuideScreen(onBack = { screen = Screen.CAMERA })
                    Screen.SETTINGS -> SettingsScreen(prefs, onBack = { screen = Screen.CAMERA })
                }
            }
        }
    }
}
