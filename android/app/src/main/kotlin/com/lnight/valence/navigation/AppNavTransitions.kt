@file:OptIn(androidx.compose.animation.ExperimentalAnimationApi::class)

package com.lnight.valence.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavBackStackEntry

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.valenceEnterTransition(
    conversationMorph: Boolean,
    slideOffsetPx: Int,
): EnterTransition {
    val enteringConversation =
        targetState.destination.route?.startsWith(AppRoutes.CONVERSATION_ROUTE_PREFIX) == true
    return if (conversationMorph && enteringConversation) {
        fadeIn(tween(CONVERSATION_CONTENT_DURATION, easing = PROTOTYPE_EASING)) +
            scaleIn(
                initialScale = CONVERSATION_CONTENT_INITIAL_SCALE,
                animationSpec = tween(CONVERSATION_CONTENT_DURATION, easing = PROTOTYPE_EASING),
            )
    } else {
        slideInHorizontally(tween(SCREEN_ENTER_DURATION, easing = PROTOTYPE_EASING)) { slideOffsetPx } +
            fadeIn(tween(SCREEN_ENTER_DURATION, easing = PROTOTYPE_EASING))
    }
}

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.valenceExitTransition(
    conversationMorph: Boolean,
    slideOffsetPx: Int,
): ExitTransition {
    val enteringConversation =
        initialState.destination.route == AppRoutes.CHAT_LIST &&
            targetState.destination.route?.startsWith(AppRoutes.CONVERSATION_ROUTE_PREFIX) == true
    return if (conversationMorph && enteringConversation) {
        fadeOut(tween(0))
    } else {
        slideOutHorizontally(tween(SCREEN_EXIT_DURATION, easing = PROTOTYPE_EASING)) { -slideOffsetPx } +
            fadeOut(tween(SCREEN_EXIT_DURATION, easing = PROTOTYPE_EASING))
    }
}

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.valencePopEnterTransition(
    slideOffsetPx: Int,
): EnterTransition =
    slideInHorizontally(tween(SCREEN_ENTER_DURATION, easing = PROTOTYPE_EASING)) { -slideOffsetPx } +
        fadeIn(tween(SCREEN_ENTER_DURATION, easing = PROTOTYPE_EASING))

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.valencePopExitTransition(
    slideOffsetPx: Int,
): ExitTransition =
    slideOutHorizontally(tween(SCREEN_EXIT_DURATION, easing = PROTOTYPE_EASING)) { slideOffsetPx } +
        fadeOut(tween(SCREEN_EXIT_DURATION, easing = PROTOTYPE_EASING))

private const val CONVERSATION_CONTENT_DURATION = 300
private const val SCREEN_ENTER_DURATION = 320
private const val SCREEN_EXIT_DURATION = 220
private const val CONVERSATION_CONTENT_INITIAL_SCALE = 0.96f
private val PROTOTYPE_EASING = CubicBezierEasing(0.2f, 0f, 0f, 1f)
