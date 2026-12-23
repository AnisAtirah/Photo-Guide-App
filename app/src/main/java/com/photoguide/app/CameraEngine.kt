package com.photoguide.app

import android.content.Context
import android.util.Log
import android.util.Size
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.concurrent.futures.await
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

/** Wraps CameraX: preview, full-quality capture, live analysis and camera controls. */
class CameraEngine(private val context: Context) {

    private var provider: ProcessCameraProvider? = null
    private var extensions: ExtensionsManager? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    var nightExtensionActive: Boolean = false
        private set

    suspend fun init() {
        val p = ProcessCameraProvider.getInstance(context).await()
        provider = p
        extensions = try {
            ExtensionsManager.getInstanceAsync(context, p).await()
        } catch (e: Exception) {
            Log.w(TAG, "Extensions not available", e)
            null
        }
    }

    fun hasFrontCamera(): Boolean = try {
        provider?.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) == true
    } catch (e: Exception) {
        false
    }

    fun bind(
        owner: LifecycleOwner,
        previewView: PreviewView,
        front: Boolean,
        aspect: AspectOption,
        analyzer: ImageAnalysis.Analyzer?,
        wantNight: Boolean,
        flash: FlashOption,
        rotation: Int,
    ) {
        val p = provider ?: return
        val ratio = if (aspect == AspectOption.R9_16) AspectRatio.RATIO_16_9 else AspectRatio.RATIO_4_3
        val ratioStrategy = AspectRatioStrategy(ratio, AspectRatioStrategy.FALLBACK_RULE_AUTO)

        val preview = Preview.Builder()
            .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(ratioStrategy).build())
            .build()
        preview.setSurfaceProvider(previewView.surfaceProvider)

        val capture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(ratioStrategy)
                    .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                    .build()
            )
            .setJpegQuality(95)
            .setFlashMode(flashMode(flash))
            .setTargetRotation(rotation)
            .build()

        var selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        var useNight = false
        val em = extensions
        if (wantNight && em != null) {
            try {
                if (em.isExtensionAvailable(selector, ExtensionMode.NIGHT)) {
                    selector = em.getExtensionEnabledCameraSelector(selector, ExtensionMode.NIGHT)
                    useNight = true
                }
            } catch (e: Exception) {
                Log.w(TAG, "Night extension check failed", e)
            }
        }

        // Extensions don't allow live analysis, so we skip it when the phone's Night mode is on.
        val analysis = if (analyzer != null && !useNight) {
            ImageAnalysis.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setAspectRatioStrategy(ratioStrategy)
                        .setResolutionStrategy(
                            ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                        )
                        .build()
                )
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { it.setAnalyzer(analysisExecutor, analyzer) }
        } else null

        fun group(withAnalysis: Boolean): UseCaseGroup {
            val b = UseCaseGroup.Builder().addUseCase(preview).addUseCase(capture)
            if (withAnalysis && analysis != null) b.addUseCase(analysis)
            previewView.viewPort?.let { b.setViewPort(it) }
            return b.build()
        }

        p.unbindAll()
        camera = try {
            p.bindToLifecycle(owner, selector, group(true))
        } catch (e: Exception) {
            Log.w(TAG, "Bind with analysis failed, trying without", e)
            p.unbindAll()
            p.bindToLifecycle(owner, selector, group(false))
        }
        imageCapture = capture
        nightExtensionActive = useNight
    }

    fun setFlash(flash: FlashOption) {
        imageCapture?.flashMode = flashMode(flash)
    }

    fun setRotation(rotation: Int) {
        imageCapture?.targetRotation = rotation
    }

    fun setZoom(ratio: Float) {
        val cam = camera ?: return
        val max = cam.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f
        cam.cameraControl.setZoomRatio(ratio.coerceIn(1f, max))
    }

    /** value 0..1, 0.5 = no change */
    fun setExposure(value: Float) {
        val cam = camera ?: return
        val state = cam.cameraInfo.exposureState
        if (!state.isExposureCompensationSupported) return
        val range = state.exposureCompensationRange
        val index = (range.lower + (range.upper - range.lower) * value).roundToInt()
        cam.cameraControl.setExposureCompensationIndex(index.coerceIn(range.lower, range.upper))
    }

    /** The slider value (0..1) that gives about +1 stop, for Night mode. */
    fun plusOneStopValue(): Float {
        val cam = camera ?: return 0.5f
        val state = cam.cameraInfo.exposureState
        if (!state.isExposureCompensationSupported) return 0.5f
        val range = state.exposureCompensationRange
        val step = state.exposureCompensationStep.toFloat()
        if (step <= 0f || range.upper == range.lower) return 0.5f
        val index = (1f / step).roundToInt().coerceAtMost(range.upper)
        return (index - range.lower).toFloat() / (range.upper - range.lower)
    }

    fun focus(previewView: PreviewView, x: Float, y: Float) {
        val cam = camera ?: return
        val point = previewView.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point)
            .setAutoCancelDuration(4, TimeUnit.SECONDS)
            .build()
        cam.cameraControl.startFocusAndMetering(action)
    }

    suspend fun capture(file: File, mirror: Boolean): File {
        val ic = imageCapture ?: throw IllegalStateException("Camera not ready")
        val meta = ImageCapture.Metadata().apply { isReversedHorizontal = mirror }
        val options = ImageCapture.OutputFileOptions.Builder(file).setMetadata(meta).build()
        return suspendCancellableCoroutine { cont ->
            ic.takePicture(options, ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    cont.resume(file)
                }

                override fun onError(exception: ImageCaptureException) {
                    cont.resumeWithException(exception)
                }
            })
        }
    }

    fun release() {
        provider?.unbindAll()
        analysisExecutor.shutdown()
    }

    private fun flashMode(f: FlashOption) = when (f) {
        FlashOption.OFF -> ImageCapture.FLASH_MODE_OFF
        FlashOption.AUTO -> ImageCapture.FLASH_MODE_AUTO
        FlashOption.ON -> ImageCapture.FLASH_MODE_ON
    }

    companion object {
        private const val TAG = "CameraEngine"
    }
}
