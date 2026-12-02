package dev.troupe.android.core.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally

internal val TroupeEaseOut = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
private val TroupeExitEasing = CubicBezierEasing(0.4f, 0f, 1f, 1f)

internal const val TroupePushDuration = 220
internal const val TroupePopDuration = 160

internal fun troupeEnter(offset: Int, duration: Int = TroupePushDuration) =
    slideInHorizontally(tween(duration, easing = TroupeEaseOut)) { offset } +
        fadeIn(tween(duration, easing = TroupeEaseOut))

internal fun troupeExit(offset: Int, duration: Int = TroupePopDuration) =
    slideOutHorizontally(tween(duration, easing = TroupeExitEasing)) { offset } +
        fadeOut(tween(duration, easing = TroupeExitEasing))
