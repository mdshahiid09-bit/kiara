package com.flexiblesoftware.kiara.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

enum class OrbState(val label: String) {
    IDLE("Idle"),
    LISTENING("Listening"),
    PROCESSING("Processing"),
    THINKING("Thinking"),
    SPEAKING("Speaking"),
    HAPPY("Happy"),
    EMPATHETIC("Empathetic"),
    EXCITED("Excited"),
    ERROR("Error"),
    OFFLINE("Offline"),
    INTERRUPTED("Interrupted")
}

@Composable
fun KiaraOrb(
    state: OrbState,
    modifier: Modifier = Modifier,
    size: Dp = 156.dp,
    audioAmplitude: Float = 0f,
    primaryColor: Color = KiaraPalette.Cyan,
    secondaryColor: Color = KiaraPalette.Violet,
    glowIntensity: Float = 0.75f,
    reducedMotion: Boolean = false,
    lowEffectsMode: Boolean = false
) {
    val activeColors = when (state) {
        OrbState.ERROR -> Pair(KiaraPalette.Error, KiaraPalette.Pink)
        OrbState.OFFLINE -> Pair(KiaraPalette.TextSecondary, Color(0xFF475569))
        OrbState.LISTENING -> Pair(KiaraPalette.Cyan, KiaraPalette.Blue)
        OrbState.SPEAKING -> Pair(KiaraPalette.Violet, KiaraPalette.Pink)
        OrbState.HAPPY, OrbState.EXCITED -> Pair(KiaraPalette.Pink, KiaraPalette.Cyan)
        OrbState.EMPATHETIC -> Pair(Color(0xFFA78BFA), KiaraPalette.Pink)
        OrbState.INTERRUPTED -> Pair(KiaraPalette.Warning, KiaraPalette.Cyan)
        else -> Pair(primaryColor, secondaryColor)
    }

    val pulse = if (reducedMotion) {
        1.0f
    } else {
        val transition = rememberInfiniteTransition(label = "orbPulse")
        val p by transition.animateFloat(
            initialValue = 0.94f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (lowEffectsMode) 2400 else 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulseVal"
        )
        p
    }

    val rotation = if (reducedMotion || lowEffectsMode) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "orbSpin")
        val r by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 7000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "rotVal"
        )
        r
    }

    val clampedAmp = audioAmplitude.coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "KIARA Orb: ${state.label}" }
    ) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val baseRadius = this.size.minDimension * 0.34f * pulse * (1f + clampedAmp * 0.18f)

        if (!lowEffectsMode) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        activeColors.first.copy(alpha = 0.38f * glowIntensity),
                        activeColors.second.copy(alpha = 0.16f * glowIntensity),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseRadius * 1.65f
                ),
                radius = baseRadius * 1.65f,
                center = center
            )
        }

        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(activeColors.first, activeColors.second),
                start = Offset(center.x - baseRadius, center.y - baseRadius),
                end = Offset(center.x + baseRadius, center.y + baseRadius)
            ),
            radius = baseRadius,
            center = center
        )

        drawCircle(
            color = Color.White.copy(alpha = 0.25f),
            radius = baseRadius * 0.72f,
            center = Offset(center.x - baseRadius * 0.18f, center.y - baseRadius * 0.18f)
        )

        // Subtle orbital ring
        drawCircle(
            color = activeColors.first.copy(alpha = 0.55f),
            radius = baseRadius * 1.18f,
            center = center,
            style = Stroke(width = 3f)
        )

        // Audio-synchronized particles only when real amplitude > 0 and not low-effects
        if (!lowEffectsMode && !reducedMotion && (clampedAmp > 0.02f || state == OrbState.PROCESSING || state == OrbState.THINKING)) {
            val dotCount = 8
            val orbitRadius = baseRadius * (1.28f + clampedAmp * 0.25f)
            for (i in 0 until dotCount) {
                val angleRad = Math.toRadians((rotation + i * (360.0 / dotCount)))
                val x = center.x + (orbitRadius * cos(angleRad)).toFloat()
                val y = center.y + (orbitRadius * sin(angleRad)).toFloat()
                drawCircle(
                    color = if (i % 2 == 0) activeColors.first else activeColors.second,
                    radius = 4f + clampedAmp * 4f,
                    center = Offset(x, y)
                )
            }
        }
    }
}
