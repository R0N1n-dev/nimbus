package com.nimbus.downloader.core.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nimbus.downloader.core.designsystem.theme.NimbusThemeValues

@Composable
fun ProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color? = null,
    track: Color? = null,
    strokeWidth: Dp = 6.dp,
    centerContent: (@Composable () -> Unit)? = null,
) {
    val palette = NimbusThemeValues.palette
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(350),
        label = "ringProgress",
    )
    Box(modifier = modifier.size(52.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = track ?: palette.surfaceAlt,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = color ?: palette.mintDeep,
                startAngle = -90f,
                sweepAngle = 360f * animated,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        centerContent?.invoke()
    }
}

@Composable
fun FlatLinearProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color? = null,
    track: Color? = null,
    height: Dp = 8.dp,
) {
    val palette = NimbusThemeValues.palette
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(350),
        label = "linearProgress",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(track ?: palette.surfaceAlt),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animated)
                .height(height)
                .clip(RoundedCornerShape(50))
                .background(color ?: palette.mintDeep),
        )
    }
}

@Composable
fun SegmentBar(
    segmentFractions: List<Float>,
    modifier: Modifier = Modifier,
    activeColor: Color? = null,
    idleColor: Color? = null,
    gap: Dp = 3.dp,
    segmentCount: Int = 24,
) {
    val palette = NimbusThemeValues.palette
    val active = activeColor ?: palette.lavenderDeep
    val idle = idleColor ?: palette.surfaceAlt
    Row(modifier = modifier) {
        val count = segmentCount
        val done = segmentFractions.count { it >= 1f }
        val partial = segmentFractions.indexOfFirst { it in 0f..1f && it > 0f && it < 1f }
        repeat(count) { index ->
            val fraction = when {
                index < done -> 1f
                index == partial -> segmentFractions[partial]
                else -> 0f
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(10.dp)
                    .padding(horizontal = gap / 2)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (fraction > 0f) active else idle)
                    .fillMaxWidth(fraction.coerceIn(0.04f, 1f)),
            )
        }
    }
}

@Composable
fun ProgressLabel(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle? = null,
    color: Color? = null,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    Text(
        text = text,
        style = style ?: type.bodySmall,
        color = color ?: palette.inkMuted,
        modifier = modifier,
    )
}

@Composable
fun CenterLabel(
    top: String,
    bottom: String?,
    modifier: Modifier = Modifier,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = top, style = type.title, color = palette.ink)
        if (bottom != null) {
            Text(text = bottom, style = type.label, color = palette.inkMuted)
        }
    }
}
