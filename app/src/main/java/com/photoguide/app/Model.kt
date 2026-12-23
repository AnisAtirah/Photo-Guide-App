package com.photoguide.app

enum class GridType(val label: String) {
    THIRDS("Rule of thirds"),
    PHI("Golden ratio"),
    SPIRAL("Golden spiral"),
    CENTER("Centre cross"),
    DIAGONAL("Diagonals"),
    SQUARE("Square"),
    NONE("Off"),
}

enum class Look(val label: String) {
    NATURAL("Natural"),
    VIVID("Vivid"),
    WARM_FILM("Warm Film"),
    SOFT_PASTEL("Soft Pastel"),
    COOL_FADE("Cool Fade"),
    MONO("Mono"),
    GOLDEN("Golden"),
}

enum class ShotMode(
    val label: String,
    val grid: GridType,
    val suggestedLook: Look,
    val front: Boolean = false,
    val faces: Boolean = false,
    val level: Boolean = false,
) {
    PORTRAIT("Portrait", GridType.THIRDS, Look.NATURAL, faces = true),
    SELFIE("Selfie", GridType.THIRDS, Look.SOFT_PASTEL, front = true, faces = true),
    GROUP("Group", GridType.THIRDS, Look.NATURAL, faces = true, level = true),
    LANDSCAPE("Landscape", GridType.THIRDS, Look.VIVID, level = true),
    FOOD("Food", GridType.CENTER, Look.WARM_FILM),
    NIGHT("Night", GridType.THIRDS, Look.NATURAL, level = true),
    ARCHITECTURE("Architecture", GridType.SQUARE, Look.MONO, level = true),
    PRODUCT("Product", GridType.CENTER, Look.NATURAL, level = true),
}

enum class AspectOption(val label: String, val ratio: Float) {
    R3_4("3:4", 3f / 4f),
    R1_1("1:1", 1f),
    R9_16("9:16", 9f / 16f),
}

enum class FlashOption(val label: String) {
    OFF("Off"),
    AUTO("Auto"),
    ON("On"),
}

enum class Panel { NONE, TOUCH_UP, LOOKS }

enum class TouchUp(val label: String, val needsFace: Boolean) {
    SMOOTH("Smooth skin", true),
    BRIGHTEN("Brighten", true),
    SLIM("Slim face", true),
    EYES("Big eyes", true),
    BACKGROUND("Soft background", false),
}

data class EditSettings(
    val look: Look,
    val lookStrength: Float,
    val touchUps: Map<TouchUp, Float>,
) {
    val needsStyled: Boolean
        get() = (look != Look.NATURAL && lookStrength > 0.01f) || touchUps.values.any { it > 0.01f }
}
