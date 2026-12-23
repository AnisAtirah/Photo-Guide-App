package com.photoguide.app

import kotlin.math.abs

data class Hint(val text: String, val good: Boolean = false)

/** Turns what the camera and sensors see into one short hint for the current mode. */
object HintEngine {

    fun hint(
        mode: ShotMode,
        frame: FrameInfo,
        motion: MotionInfo,
        boxAspect: Float,
        flash: FlashOption,
        nightExtension: Boolean,
    ): Hint {
        val dark = frame.brightness < 45f
        val veryBright = frame.brightness > 215f

        // Shared checks first.
        if (mode != ShotMode.NIGHT && dark) {
            return if (mode == ShotMode.SELFIE) Hint("Too dark. Face a window or a light")
            else Hint("Too dark. Find more light, or try Night mode")
        }
        if (mode.level && mode != ShotMode.FOOD && abs(motion.tilt) > 2.5f) {
            return Hint("Straighten the phone. Line up the level lines")
        }

        return when (mode) {
            ShotMode.PORTRAIT -> portrait(frame, boxAspect)
            ShotMode.SELFIE -> selfie(frame, boxAspect)
            ShotMode.GROUP -> group(frame, boxAspect)
            ShotMode.LANDSCAPE -> when {
                veryBright -> Hint("Very bright. Drag the slider left a little")
                else -> CompositionCoach.landscapeHint(CompositionCoach.horizonInBox(frame, boxAspect))
            }
            ShotMode.FOOD -> when {
                flash == FlashOption.ON -> Hint("Turn off the flash for food")
                dark -> Hint("Too dark. Move near a window")
                motion.flatness in 8f..30f -> Hint("Hold the phone flatter for a top-down shot")
                else -> CompositionCoach.objectHint(mode, frame, boxAspect) ?: when {
                    motion.flatness < 8f -> Hint("Nice and flat. Great top-down shot", good = true)
                    else -> Hint("Shoot from straight above, or low and close")
                }
            }
            ShotMode.NIGHT -> when {
                motion.shake > 0.25f -> Hint("Too much shake. Rest the phone on something")
                flash == FlashOption.ON -> Hint("Try without flash. Use street lights instead")
                nightExtension -> Hint("Phone Night mode on. Hold still while it shoots", good = true)
                else -> Hint("Hold still. I'll wait for a steady moment", good = true)
            }
            ShotMode.ARCHITECTURE -> when {
                abs(motion.pitch) > 7f -> Hint("Keep the phone upright so walls stay straight")
                else -> Hint("Upright and straight. Look for symmetry", good = true)
            }
            ShotMode.PRODUCT -> when {
                veryBright -> Hint("Too much glare. Move away from direct light")
                else -> CompositionCoach.objectHint(mode, frame, boxAspect)
                    ?: Hint("Point the camera at the object. A plain background helps")
            }
        }
    }

    private fun mapped(frame: FrameInfo, boxAspect: Float) =
        frame.faces.map { FrameMapper.mapBox(it.box, frame, boxAspect) to it }

    private fun portrait(frame: FrameInfo, boxAspect: Float): Hint {
        val faces = mapped(frame, boxAspect)
        if (faces.isEmpty()) return Hint("Point the camera at a face")
        val (box, face) = faces.maxBy { it.first.height() * it.first.width() }
        val eyeY = listOfNotNull(face.leftEye, face.rightEye)
            .takeIf { it.isNotEmpty() }
            ?.map { FrameMapper.mapY(it.y, frame, boxAspect) }
            ?.average()?.toFloat()
            ?: (box.top + box.height() * 0.4f)
        return when {
            face.eyesOpen == false -> Hint("Eyes are closed. Wait a moment")
            box.top < 0.0f -> Hint("Head is cut off. Step back or aim a little higher")
            box.bottom > 1.0f -> Hint("Don't cut the chin. Step back a little")
            box.height() < 0.16f -> Hint("Step closer. Fill the frame with the face")
            eyeY > 0.44f -> Hint("Aim a little lower so the eyes sit on the top line")
            eyeY < 0.22f -> Hint("Aim a little higher. Leave some space above the head")
            else -> Hint("Looks good. Hold still and shoot", good = true)
        }
    }

    private fun selfie(frame: FrameInfo, boxAspect: Float): Hint {
        val faces = mapped(frame, boxAspect)
        if (faces.isEmpty()) return Hint("Look at the screen to find your face")
        val (box, face) = faces.maxBy { it.first.height() * it.first.width() }
        return when {
            face.eyesOpen == false -> Hint("Eyes are closed. Try again")
            box.height() > 0.62f -> Hint("Too close, faces look wider. Hold the phone further")
            box.top < 0.0f -> Hint("Hold the phone a bit higher")
            box.height() < 0.18f -> Hint("Bring the phone a little closer")
            frame.brightness < 70f -> Hint("Face the light for a brighter selfie")
            !CompositionCoach.faceInSelfieOval(box) -> Hint("Move your face into the oval")
            else -> Hint("Nice. Use the timer for a steady shot", good = true)
        }
    }

    private fun group(frame: FrameInfo, boxAspect: Float): Hint {
        val faces = mapped(frame, boxAspect)
        if (faces.isEmpty()) return Hint("Point the camera at the group")
        val count = faces.size
        val label = if (count == 1) "1 face" else "$count faces"
        return when {
            faces.any { it.first.left < 0.02f || it.first.right > 0.98f || it.first.top < 0f } ->
                Hint("$label. Someone is at the edge. Step back")
            faces.any { it.second.eyesOpen == false } -> Hint("$label. Someone blinked. Wait a moment")
            else -> CompositionCoach.groupHint(faces.map { it.first })?.let { Hint("$label. ${it.text}") }
                ?: Hint("$label found. Everyone is in", good = true)
        }
    }
}
