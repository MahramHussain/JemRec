package com.jemcik.jemrec.playback

import android.content.Context
import androidx.core.content.edit
import com.jemcik.jemrec.Prefs

internal object PlaybackSpeed {
    const val KEY = "playback_speed"
    private val options = listOf(1f, 1.5f, 1.75f, 2f)

    fun next(current: Float): Float = options[(options.indexOf(current) + 1) % options.size]

    fun of(context: Context): Float =
        Prefs.of(context).getFloat(KEY, 1f).takeIf { it in options } ?: 1f

    fun set(context: Context, speed: Float) {
        require(speed in options)
        Prefs.of(context).edit { putFloat(KEY, speed) }
    }
}
