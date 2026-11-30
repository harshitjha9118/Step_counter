package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalFitnessColors
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun CircularStepGauge(
    steps: Long,
    goal: Int,
    progressFraction: Float,
    isGoalReached: Boolean,
    modifier: Modifier = Modifier
) {
    val fitnessColors = LocalFitnessColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val goldColor = fitnessColors.goldAccent
    val trackColor = fitnessColors.ringTrack
    val glowColor = if (isGoalReached) goldColor.copy(alpha = 0.24f) else fitnessColors.ringGlow

    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessVeryLow
        ),
        label = "step_ring_progress"
    )

    val animatedSteps by animateIntAsState(
        targetValue = steps.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "step_count_number"
    )

    val numberFormat = NumberFormat.getIntegerInstance(Locale.getDefault())
    val formattedSteps = numberFormat.format(animatedSteps)
    val formattedGoal = numberFormat.format(goal)
    val percentage = (progressFraction * 100f).toInt().coerceIn(0, 999)
    val remaining = (goal - steps).coerceAtLeast(0L)

    Box(
        modifier = modifier
            .widthIn(max = 296.dp)
            .aspectRatio(1f)
            .testTag("circular_step_gauge")
            .semantics {
                contentDescription = "$formattedSteps steps of $formattedGoal daily goal, $percentage percent completed"
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = size.minDimension * 0.082f
            val inset = strokeWidth * 1.1f
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = arcSize.width / 2f

            // Subtle ambient glow aura behind the ring
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowColor, Color.Transparent),
                    center = center,
                    radius = size.minDimension * 0.52f
                ),
                radius = size.minDimension * 0.52f,
                center = center
            )

            // Fine precision inner tick dial
            val tickCount = 48
            val innerTickOuter = radius - strokeWidth * 0.85f
            val innerTickInner = innerTickOuter - strokeWidth * 0.28f
            for (i in 0 until tickCount) {
                val angleDeg = -90f + (i * (360f / tickCount))
                val rad = angleDeg * (PI / 180.0)
                val isMajor = i % 6 == 0
                val startR = if (isMajor) innerTickInner - 3.dp.toPx() else innerTickInner
                val start = Offset(
                    x = center.x + (startR * cos(rad)).toFloat(),
                    y = center.y + (startR * sin(rad)).toFloat()
                )
                val end = Offset(
                    x = center.x + (innerTickOuter * cos(rad)).toFloat(),
                    y = center.y + (innerTickOuter * sin(rad)).toFloat()
                )
                drawLine(
                    color = trackColor.copy(alpha = if (isMajor) 0.9f else 0.45f),
                    start = start,
                    end = end,
                    strokeWidth = if (isMajor) 2.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Full 360 background track
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Active animated gradient progress arc
            val sweepAngle = (animatedProgress * 360f).coerceAtLeast(if (steps > 0L) 4f else 0f)
            if (sweepAngle > 0f) {
                val activeColors = if (isGoalReached) {
                    listOf(primaryColor, goldColor, primaryColor)
                } else {
                    listOf(tertiaryColor, primaryColor, primaryColor)
                }
                val arcBrush = Brush.sweepGradient(
                    colors = activeColors,
                    center = center
                )

                // Soft outer bloom on arc
                drawArc(
                    brush = arcBrush,
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    alpha = 0.25f,
                    style = Stroke(width = strokeWidth * 1.45f, cap = StrokeCap.Round)
                )

                // Crisp main progress arc
                drawArc(
                    brush = arcBrush,
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )

                // Leading indicator orb at arc tip
                val tipRad = (-90f + sweepAngle) * (PI / 180.0)
                val tipOffset = Offset(
                    x = center.x + (radius * cos(tipRad)).toFloat(),
                    y = center.y + (radius * sin(tipRad)).toFloat()
                )
                drawCircle(
                    color = Color.White,
                    radius = strokeWidth * 0.28f,
                    center = tipOffset
                )
            }
        }

        // Center Typography Readout
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            if (isGoalReached) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .background(
                            color = goldColor.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(50)
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EmojiEvents,
                        contentDescription = null,
                        tint = goldColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Goal Achieved",
                        style = MaterialTheme.typography.labelMedium,
                        color = goldColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Rounded.DirectionsWalk,
                    contentDescription = null,
                    tint = primaryColor,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = formattedSteps,
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                modifier = Modifier.testTag("today_step_count_text")
            )

            Text(
                text = "of $formattedGoal steps",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .background(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(50)
                    )
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (isGoalReached) {
                        "$percentage% • Keep moving!"
                    } else {
                        "$percentage% • ${numberFormat.format(remaining)} left"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}
