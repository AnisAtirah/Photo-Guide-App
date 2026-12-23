package com.photoguide.app

/**
 * Short tips for each shot mode. Sources: B&H Explora composition guides,
 * Photography Mad portrait tips, Digital Camera World phone landscapes,
 * National Geographic phone food tips, Android Central low-light tips.
 */
object Guides {
    val tips: Map<ShotMode, List<String>> = mapOf(
        ShotMode.PORTRAIT to listOf(
            "Put the eyes on the top grid line, about one third down from the top.",
            "Hold the phone at the person's eye level.",
            "Fill the frame with the face. Don't cut off the chin.",
            "Leave a little space above the head. The closer you are, the less you need.",
            "Use soft light: near a window or in the shade, not harsh midday sun.",
            "Pick a plain background, or turn on Soft background.",
        ),
        ShotMode.SELFIE to listOf(
            "Face the light. A window in front of you is best.",
            "Hold the phone a little above eye level.",
            "Don't hold it too close, or your face looks wider.",
            "Use the timer so your hand doesn't shake when you tap.",
        ),
        ShotMode.GROUP to listOf(
            "Keep everyone at about the same distance from the phone.",
            "Leave space at the edges so nobody gets cut off.",
            "Hold the phone straight. Watch the level line.",
            "Take a few shots in a row, someone always blinks.",
        ),
        ShotMode.LANDSCAPE to listOf(
            "Put the horizon on the top or bottom grid line, not in the middle.",
            "Keep the horizon straight with the level line.",
            "Shoot at golden hour: just after sunrise or just before sunset.",
            "Avoid midday sun, it gives harsh shadows.",
            "Use leading lines like roads, rivers or fences to pull the eye in.",
            "Add something in front, like rocks or flowers, for depth.",
        ),
        ShotMode.FOOD to listOf(
            "Shoot straight down from above. Hold the phone flat.",
            "Turn off the flash. Use window light instead.",
            "Turn off yellow lamps, they mix badly with daylight.",
            "Keep the plate simple. Move away things that distract.",
            "Get the photo right first. A look can't save a weak photo.",
        ),
        ShotMode.NIGHT to listOf(
            "Hold very still, or rest the phone on something.",
            "Use the 3 second timer so tapping doesn't shake the phone.",
            "Avoid flash. Use street lights or shop lights as your light.",
            "Avoid zoom at night, it makes photos noisy.",
            "Ask people to stay still for a moment.",
        ),
        ShotMode.ARCHITECTURE to listOf(
            "Keep the phone upright so walls stay straight.",
            "Step back instead of tilting the phone up.",
            "Look for symmetry and stand in the middle.",
            "Use lines and patterns to make the shot strong.",
        ),
        ShotMode.PRODUCT to listOf(
            "Fill the frame with the object.",
            "Use a clean, plain background.",
            "Use soft light from the side, like a window.",
            "Watch out for glare on shiny surfaces.",
            "Try a few angles: straight on, from above, and at 45 degrees.",
        ),
    )

    val intro: List<Pair<String, String>> = listOf(
        "Pick a mode" to "Choose Portrait, Landscape, Food and more under the shutter. Each mode turns on the right grid. Double tap the screen, or the round arrow at the top right, to switch between front and back camera.",
        "Follow the live guide" to "In Portrait, pick a pose outline and line the person up with it. Other modes show where the horizon, the object or your face should sit. A small hint at the top tells you what to change.",
        "Add your look" to "Tap the circles for colour looks, and the wand for touch-ups. Your original photo is always saved too.",
    )
}
