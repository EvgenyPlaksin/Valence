@file:Suppress("MagicNumber")

package com.lnight.valence.features.auth.impl.ui

import android.view.ViewTreeObserver
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.lnight.valence.core.uitheme.ValenceLogo
import com.lnight.valence.core.uitheme.ValenceScallop9Shape
import com.lnight.valence.core.uitheme.ValenceSpacing
import com.lnight.valence.features.auth.impl.R
import com.lnight.valence.features.auth.impl.presentation.OnboardingFailure
import com.lnight.valence.features.auth.impl.presentation.OnboardingUiAction
import com.lnight.valence.features.auth.impl.presentation.OnboardingUiState
import kotlinx.coroutines.flow.collect

@Composable
@Suppress("LongMethod")
fun OnboardingScreen(
    state: OnboardingUiState,
    onAction: (OnboardingUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val rootView = LocalView.current.rootView
    val imeVisibleState = remember(rootView) { mutableStateOf(false) }
    DisposableEffect(rootView) {
        val listener =
            ViewTreeObserver.OnGlobalLayoutListener {
                val imeVisible =
                    ViewCompat
                        .getRootWindowInsets(rootView)
                        ?.isVisible(WindowInsetsCompat.Type.ime()) == true
                if (imeVisibleState.value != imeVisible) {
                    imeVisibleState.value = imeVisible
                }
            }
        rootView.viewTreeObserver.addOnGlobalLayoutListener(listener)
        listener.onGlobalLayout()
        onDispose {
            if (rootView.viewTreeObserver.isAlive) {
                rootView.viewTreeObserver.removeOnGlobalLayoutListener(listener)
            }
        }
    }
    val nicknameFocused = remember { mutableStateOf(false) }
    val imeVisible = imeVisibleState.value
    val imeWasVisible = remember { mutableStateOf(false) }
    val imeDismissed = remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible) {
        if (imeVisible) {
            imeWasVisible.value = true
            imeDismissed.value = false
        } else if (imeWasVisible.value) {
            imeDismissed.value = true
        }
    }
    val compactLayout = imeVisible || (nicknameFocused.value && !imeDismissed.value)
    Surface(
        modifier =
            modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding(),
        color = scheme.background,
        contentColor = scheme.onSurface,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val scrollModifier =
                if (maxHeight < 720.dp) {
                    Modifier.verticalScroll(rememberScrollState())
                } else {
                    Modifier
                }
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(scrollModifier)
                        .heightIn(min = maxHeight)
                        .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(20.dp))
                OnboardingEmblem(
                    isRegistering = state.isRegistering,
                    modifier = Modifier.align(Alignment.Start),
                )
                Spacer(Modifier.height(26.dp))
                OnboardingCopy(compactLayout = compactLayout)
                Spacer(Modifier.height(28.dp))
                OnboardingNicknameField(
                    state = state,
                    onAction = onAction,
                    onFocusChanged = { nicknameFocused.value = it },
                    onFieldClick = { imeDismissed.value = false },
                )
                if (state.failure != null) {
                    OnboardingError(
                        failure = state.failure,
                        onDismiss = { onAction(OnboardingUiAction.DismissError) },
                    )
                }
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.height(24.dp))
                OnboardingCreateButton(
                    isRegistering = state.isRegistering,
                    onClick = { onAction(OnboardingUiAction.CreateMailboxClicked) },
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.onboarding_footer),
                    color = scheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    letterSpacing = 0.24.sp,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                )
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun OnboardingCopy(compactLayout: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Column {
        Text(
            text = stringResource(R.string.onboarding_title),
            color = scheme.onSurface,
            modifier = Modifier.fillMaxWidth().widthIn(max = 310.dp),
            style =
                MaterialTheme.typography.displaySmall.copy(
                    fontSize = 40.sp,
                    lineHeight = 42.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-1.2).sp,
                ),
        )
        AnimatedVisibility(
            visible = !compactLayout,
            enter =
                expandVertically(
                    expandFrom = Alignment.Top,
                    animationSpec = tween(durationMillis = 500, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)),
                ) + fadeIn(animationSpec = tween(durationMillis = 250)),
            exit =
                shrinkVertically(
                    shrinkTowards = Alignment.Top,
                    animationSpec = tween(durationMillis = 500, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)),
                ) + fadeOut(animationSpec = tween(durationMillis = 250)),
        ) {
            Column {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.onboarding_description),
                    modifier = Modifier.fillMaxWidth().testTag(ONBOARDING_DESCRIPTION_TAG),
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun OnboardingNicknameField(
    state: OnboardingUiState,
    onAction: (OnboardingUiAction) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onFieldClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Press) onFieldClick()
        }
    }
    TextField(
        value = state.nickname,
        onValueChange = { onAction(OnboardingUiAction.UpdateNickname(it)) },
        modifier =
            Modifier
                .fillMaxWidth()
                .onFocusChanged { onFocusChanged(it.isFocused) }
                .testTag(ONBOARDING_NICKNAME_TAG),
        enabled = !state.isRegistering,
        interactionSource = interactionSource,
        label = { Text(stringResource(R.string.onboarding_nickname_label)) },
        placeholder = { Text(stringResource(R.string.onboarding_nickname_placeholder)) },
        supportingText = { Text(stringResource(R.string.onboarding_nickname_supporting_text)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        shape = RoundedCornerShape(20.dp),
        colors =
            TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
            ),
    )
}

@Composable
@Suppress("LongMethod")
private fun OnboardingEmblem(
    isRegistering: Boolean,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "onboarding-emblem")
    val spin by
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(if (isRegistering) 3_000 else 40_000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
            label = "onboarding-emblem-spin",
        )
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier.size(156.dp).testTag(ONBOARDING_EMBLEM_TAG),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = spin }
                    .clip(ValenceScallop9Shape)
                    .background(
                        Brush.linearGradient(
                            listOf(scheme.surfaceContainerHighest, scheme.surfaceContainerHigh),
                        ),
                    ),
        )
        OnboardingLogo(isRegistering)
    }
}

@Composable
private fun OnboardingLogo(isRegistering: Boolean) {
    if (!isRegistering) {
        ValenceLogo(Modifier.size(112.dp))
        return
    }

    val transition = rememberInfiniteTransition(label = "onboarding-logo-breath")
    val floatY by
        transition.animateFloat(
            initialValue = 0f,
            targetValue = -2.5f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "onboarding-logo-float-y",
        )
    val breathScale by
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 1.025f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "onboarding-logo-breath-scale",
        )
    ValenceLogo(
        modifier =
            Modifier
                .size(112.dp)
                .graphicsLayer {
                    translationY = floatY.dp.toPx()
                    scaleX = breathScale
                    scaleY = breathScale
                    transformOrigin =
                        androidx.compose.ui.graphics
                            .TransformOrigin(0.5f, 0.9f)
                },
    )
}

@Composable
@Suppress("LongMethod")
private fun OnboardingCreateButton(
    isRegistering: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val pulse by
        rememberInfiniteTransition(label = "onboarding-button-pulse")
            .animateFloat(
                initialValue = 1f,
                targetValue = 1.12f,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(durationMillis = 700, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                label = "onboarding-button-pulse-value",
            )
    val containerColor =
        if (isRegistering) {
            brighten(scheme.primaryContainer, pulse)
        } else {
            scheme.primary
        }
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(64.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (isRegistering) OnboardingRipples()
        Button(
            onClick = onClick,
            enabled = !isRegistering,
            modifier =
                Modifier
                    .fillMaxWidth(if (isRegistering) 0.88f else 1f)
                    .height(56.dp)
                    .animateContentSize()
                    .testTag(ONBOARDING_CREATE_BUTTON_TAG),
            shape = CircleShape,
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = containerColor,
                    contentColor = scheme.onPrimary,
                    disabledContainerColor = scheme.primaryContainer,
                    disabledContentColor = scheme.onPrimaryContainer,
                ),
        ) {
            AnimatedContent(targetState = isRegistering, label = "onboarding-button-content") { loading ->
                if (loading) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = scheme.onPrimaryContainer,
                            strokeWidth = 2.5.dp,
                        )
                        Text(
                            text = stringResource(R.string.onboarding_generating_keys),
                            fontSize = 14.sp,
                            maxLines = 1,
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.onboarding_create_mailbox),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun brighten(
    color: Color,
    factor: Float,
) = Color(
    red = (color.red * factor).coerceAtMost(1f),
    green = (color.green * factor).coerceAtMost(1f),
    blue = (color.blue * factor).coerceAtMost(1f),
    alpha = color.alpha,
)

@Composable
private fun OnboardingRipples() {
    RippleRing(startDelayMillis = 0)
    RippleRing(startDelayMillis = 660)
    RippleRing(startDelayMillis = 1_330)
}

@Composable
private fun RippleRing(startDelayMillis: Int) {
    val rippleColor = MaterialTheme.colorScheme.primary
    val progress by
        rememberInfiniteTransition(label = "onboarding-ripple-$startDelayMillis")
            .animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec =
                    infiniteRepeatable(
                        animation =
                            tween(
                                durationMillis = 2_000,
                                delayMillis = startDelayMillis,
                                easing = LinearEasing,
                            ),
                        repeatMode = RepeatMode.Restart,
                    ),
                label = "onboarding-ripple-progress-$startDelayMillis",
            )
    Canvas(Modifier.fillMaxSize()) {
        val radius = 60.dp.toPx() * (0.4f + 3f * progress)
        drawCircle(
            color = rippleColor.copy(alpha = 0.6f * (1f - progress)),
            radius = radius,
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}

@Composable
private fun OnboardingError(
    failure: OnboardingFailure,
    onDismiss: () -> Unit,
) {
    val message =
        when (failure) {
            OnboardingFailure.VerificationFailed -> stringResource(R.string.onboarding_error_verification)
            OnboardingFailure.ConnectionFailed -> stringResource(R.string.onboarding_error_connection)
            OnboardingFailure.RegistrationFailed -> stringResource(R.string.onboarding_error_registration)
            OnboardingFailure.PreferencesSaveFailed -> stringResource(R.string.onboarding_error_preferences)
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = ValenceSpacing.Medium)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.errorContainer)
                .padding(start = 14.dp, top = 8.dp, end = 6.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodyMedium,
        )
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.testTag(ONBOARDING_DISMISS_ERROR_TAG),
        ) {
            Text(stringResource(R.string.onboarding_dismiss))
        }
    }
}

const val ONBOARDING_NICKNAME_TAG = "onboarding-nickname"
const val ONBOARDING_CREATE_BUTTON_TAG = "onboarding-create-button"
const val ONBOARDING_EMBLEM_TAG = "onboarding-emblem"
const val ONBOARDING_DESCRIPTION_TAG = "onboarding-description"
const val ONBOARDING_DISMISS_ERROR_TAG = "onboarding-dismiss-error"
