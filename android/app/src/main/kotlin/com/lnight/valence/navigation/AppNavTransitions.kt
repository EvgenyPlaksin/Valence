@file:OptIn(androidx.compose.animation.ExperimentalAnimationApi::class)

package com.lnight.valence.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavBackStackEntry

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.valenceEnterTransition(): EnterTransition {
    val enteringConversation =
        targetState.destination.route?.startsWith(AppRoutes.CONVERSATION_PATTERN) == true
    return if (enteringConversation) {
        fadeIn(tween(CONVERSATION_ENTER_DURATION)) +
            scaleIn(initialScale = 0.92f, animationSpec = tween(CONVERSATION_ENTER_DURATION))
    } else {
        slideInHorizontally(tween(SCREEN_ENTER_DURATION)) { it / SLIDE_OFFSET_DIVISOR } +
            fadeIn(tween(SCREEN_ENTER_DURATION))
    }
}

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.valenceExitTransition(): ExitTransition {
    val enteringConversation =
        targetState.destination.route?.startsWith(AppRoutes.CONVERSATION_PATTERN) == true
    return if (enteringConversation) {
        fadeOut(tween(CONVERSATION_EXIT_DURATION)) +
            scaleOut(targetScale = 0.97f, animationSpec = tween(CONVERSATION_EXIT_DURATION))
    } else {
        slideOutHorizontally(tween(SCREEN_EXIT_DURATION)) { -it / SLIDE_OFFSET_DIVISOR } +
            fadeOut(tween(SCREEN_EXIT_DURATION))
    }
}

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.valencePopEnterTransition(): EnterTransition =
    fadeIn(tween(POP_ENTER_DURATION)) + scaleIn(initialScale = 0.98f, animationSpec = tween(POP_ENTER_DURATION))

internal fun AnimatedContentTransitionScope<NavBackStackEntry>.valencePopExitTransition(): ExitTransition =
    slideOutHorizontally(tween(SCREEN_EXIT_DURATION)) { it / SLIDE_OFFSET_DIVISOR } +
        fadeOut(tween(SCREEN_EXIT_DURATION))

private const val CONVERSATION_ENTER_DURATION = 480
private const val CONVERSATION_EXIT_DURATION = 320
private const val SCREEN_ENTER_DURATION = 380
private const val SCREEN_EXIT_DURATION = 260
private const val POP_ENTER_DURATION = 280
private const val SLIDE_OFFSET_DIVISOR = 7
