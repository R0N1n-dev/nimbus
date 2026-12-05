package com.nimbus.downloader.core.designsystem.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nimbus.downloader.core.designsystem.theme.NimbusThemeValues

@Composable
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "pressScale",
    )
    return this.scale(scale)
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun SoftCard(
    modifier: Modifier = Modifier,
    background: Color? = null,
    shape: Shape = RoundedCornerShape(24.dp),
    outlined: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val palette = NimbusThemeValues.palette
    val interaction = remember { MutableInteractionSource() }
    val bg = background ?: palette.surface
    val base = modifier
        .clip(shape)
        .background(bg)
        .then(if (outlined) Modifier.border(1.dp, palette.outline, shape) else Modifier)
        .pressScale(interaction)
    if (onClick != null || onLongClick != null) {
        Row(
            modifier = base.combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick ?: {},
                onLongClick = onLongClick,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
    } else {
        Row(modifier = base, verticalAlignment = Alignment.CenterVertically) { content() }
    }
}

@Composable
fun ColumnCard(
    modifier: Modifier = Modifier,
    background: Color? = null,
    shape: Shape = RoundedCornerShape(24.dp),
    outlined: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = NimbusThemeValues.palette
    val interaction = remember { MutableInteractionSource() }
    val bg = background ?: palette.surface
    val base = modifier
        .clip(shape)
        .background(bg)
        .then(if (outlined) Modifier.border(1.dp, palette.outline, shape) else Modifier)
        .pressScale(interaction)
    if (onClick != null) {
        Column(
            modifier = base.clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
            content = content,
        )
    } else {
        Column(modifier = base, content = content)
    }
}

@Composable
fun IconTile(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    container: Color? = null,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    shape: Shape = RoundedCornerShape(16.dp),
) {
    val palette = NimbusThemeValues.palette
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(container ?: palette.lavenderContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint ?: palette.lavenderDeep,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
fun StatBadge(
    text: String,
    modifier: Modifier = Modifier,
    container: Color? = null,
    content: Color? = null,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(container ?: palette.surfaceAlt)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = type.label,
            color = content ?: palette.inkMuted,
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    Row(
        modifier = modifier.padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = type.label,
            color = palette.inkFaint,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}
