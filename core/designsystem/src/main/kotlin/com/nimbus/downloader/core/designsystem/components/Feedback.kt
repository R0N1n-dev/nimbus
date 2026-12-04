package com.nimbus.downloader.core.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nimbus.downloader.core.designsystem.theme.NimbusThemeValues

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconTile(
            icon = icon,
            size = 72.dp,
            iconSize = 32.dp,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
        )
        Text(
            text = title,
            style = type.headline,
            color = palette.ink,
            textAlign = TextAlign.Center,
        )
        Text(
            text = body,
            style = type.body,
            color = palette.inkMuted,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            PillButton(label = actionLabel, onClick = onAction, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
fun InlineNotice(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    container: androidx.compose.ui.graphics.Color? = null,
    contentColor: androidx.compose.ui.graphics.Color? = null,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    SoftCard(
        modifier = modifier.fillMaxWidth(),
        background = container ?: palette.butterContainer,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor ?: palette.butterDeep,
            modifier = Modifier
                .padding(start = 14.dp, top = 14.dp, bottom = 14.dp)
                .size(18.dp),
        )
        Text(
            text = text,
            style = type.bodySmall,
            color = contentColor ?: palette.ink,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
        )
    }
}
