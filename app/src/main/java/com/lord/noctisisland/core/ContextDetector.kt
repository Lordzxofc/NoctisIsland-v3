package com.lord.noctisisland.core

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.view.Surface
import android.view.WindowManager

object ContextDetector {

    fun isLandscape(context: Context): Boolean {
        val orientation = context.resources.configuration.orientation
        if (orientation == Configuration.ORIENTATION_LANDSCAPE) return true

        return try {
            val rotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.display?.rotation ?: Surface.ROTATION_0
            } else {
                val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                @Suppress("DEPRECATION")
                wm?.defaultDisplay?.rotation ?: Surface.ROTATION_0
            }
            rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270
        } catch (_: Exception) {
            false
        }
    }

    fun computeContext(
        isFullscreenHidden: Boolean,
        isLandscape: Boolean,
        isMediaPlaying: Boolean
    ): AppContextMode {
        return when {
            isLandscape || isFullscreenHidden -> AppContextMode.FULLSCREEN
            isMediaPlaying -> AppContextMode.MEDIA
            else -> AppContextMode.NORMAL
        }
    }
}
