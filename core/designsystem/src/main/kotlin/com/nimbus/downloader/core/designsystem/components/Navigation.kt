package com.nimbus.downloader.core.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.nimbus.downloader.core.designsystem.theme.NimbusThemeValues

data class NavDestination(
    val id: String,
    val label: String,
    val icon: ImageVector,
)

@Composable
fun NimbusBottomBar(
    destinations: List<NavDestination>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = 16.dp,
                end = 16.dp,
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 8.dp,
            )
            .clip(RoundedCornerShape(28.dp))
            .background(palette.surface)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        destinations.forEach { destination ->
            val selected = destination.id == selectedId
            val tint by animateColorAsState(
                targetValue = if (selected) palette.background else palette.inkMuted,
                animationSpec = tween(200),
                label = "navTint",
            )
            val container by animateColorAsState(
                targetValue = if (selected) palette.ink else palette.background,
                animationSpec = tween(200),
                label = "navContainer",
            )
            val scale by animateFloatAsState(
                targetValue = if (selected) 1f else 0.94f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "navScale",
            )
            val interaction = remember { MutableInteractionSource() }
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                    ) { onSelect(destination.id) }
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .scale(scale),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(container)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Icon(
                        imageVector = destination.icon,
                        contentDescription = destination.label,
                        tint = tint,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = destination.label,
                    style = type.label,
                    color = if (selected) palette.ink else palette.inkFaint,
                )
            }
        }
    }
}

@Composable
fun LargeTopBar(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, style = type.displayLarge, color = palette.ink)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = type.body,
                    color = palette.inkMuted,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        trailing?.invoke()
    }
}
