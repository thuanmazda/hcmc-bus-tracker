package com.hcmcbustracker.core.designsystem.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically

/**
 * Standardized motion choreography tokens for Saigon Transit Studio 2.0 (v1.2.1).
 */
object TransitMotion {
    const val DURATION_FAST_MS = 180
    const val DURATION_STANDARD_MS = 280
    const val DURATION_EMPHASIZED_MS = 380

    fun <T> snappySpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> gentleSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    val bannerEnter: EnterTransition =
        slideInVertically(
            initialOffsetY = { -it },
            animationSpec = tween(DURATION_STANDARD_MS, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(DURATION_FAST_MS))

    val bannerExit: ExitTransition =
        slideOutVertically(
            targetOffsetY = { -it },
            animationSpec = tween(DURATION_FAST_MS, easing = FastOutSlowInEasing)
        ) + fadeOut(animationSpec = tween(DURATION_FAST_MS))

    val pillEnter: EnterTransition =
        slideInVertically(
            initialOffsetY = { it / 2 },
            animationSpec = tween(DURATION_STANDARD_MS, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(DURATION_FAST_MS))

    val pillExit: ExitTransition =
        slideOutVertically(
            targetOffsetY = { it / 2 },
            animationSpec = tween(DURATION_FAST_MS, easing = FastOutSlowInEasing)
        ) + fadeOut(animationSpec = tween(DURATION_FAST_MS))
}
