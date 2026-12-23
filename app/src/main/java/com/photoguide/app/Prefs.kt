package com.photoguide.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Small settings store that Compose can watch. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("photoguide", Context.MODE_PRIVATE)

    private inner class BoolPref(private val key: String, default: Boolean) {
        var value by mutableStateOf(sp.getBoolean(key, default))
            private set

        fun set(v: Boolean) {
            value = v
            sp.edit().putBoolean(key, v).apply()
        }
    }

    private val _saveOriginal = BoolPref("saveOriginal", true)
    private val _hintsOn = BoolPref("hintsOn", true)
    private val _levelOn = BoolPref("levelOn", true)
    private val _darkLayout = BoolPref("darkLayout", false)
    private val _introDone = BoolPref("introDone", false)
    private val _useNightExtension = BoolPref("useNightExtension", true)
    private val _autoShootPose = BoolPref("autoShootPose", false)

    var saveOriginal: Boolean
        get() = _saveOriginal.value
        set(v) = _saveOriginal.set(v)

    var hintsOn: Boolean
        get() = _hintsOn.value
        set(v) = _hintsOn.set(v)

    var levelOn: Boolean
        get() = _levelOn.value
        set(v) = _levelOn.set(v)

    var darkLayout: Boolean
        get() = _darkLayout.value
        set(v) = _darkLayout.set(v)

    var introDone: Boolean
        get() = _introDone.value
        set(v) = _introDone.set(v)

    var useNightExtension: Boolean
        get() = _useNightExtension.value
        set(v) = _useNightExtension.set(v)

    var autoShootPose: Boolean
        get() = _autoShootPose.value
        set(v) = _autoShootPose.set(v)
}
