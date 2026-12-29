package com.nimbus.downloader.core.designsystem.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.nimbus.downloader.core.designsystem.theme.NimbusThemeValues

@Composable
fun PillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    container: Color? = null,
    contentColor: Color? = null,
    enabled: Boolean = true,
    compact: Boolean = false,
    expand: Boolean = false,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    val interaction = remember { MutableInteractionSource() }
    val bg = container ?: palette.ink
    val fg = contentColor ?: palette.background
    Row(
        modifier = modifier
            .then(if (expand) Modifier.fillMaxWidth() else Modifier)
            .clip(RoundedCornerShape(50))
            .background(if (enabled) bg else palette.surfaceAlt)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .pressScale(interaction)
            .heightIn(min = 48.dp)
            .padding(horizontal = if (compact) 14.dp else 20.dp, vertical = if (compact) 8.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (expand) Arrangement.Center else Arrangement.Start,
    ) {
        icon?.let {
            Icon(
                imageVector = it,
                contentDescription = null,
                tint = if (enabled) fg else palette.inkFaint,
                modifier = Modifier.size(if (compact) 16.dp else 18.dp),
            )
            Box(Modifier.size(6.dp))
        }
        Text(
            text = label,
            style = type.titleSmall,
            color = if (enabled) fg else palette.inkFaint,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun GhostButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    contentColor: Color? = null,
    enabled: Boolean = true,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    val interaction = remember { MutableInteractionSource() }
    val tint = when {
        !enabled -> palette.inkFaint
        else -> contentColor ?: palette.inkMuted
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .pressScale(interaction)
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let {
            Icon(
                imageVector = it,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(17.dp),
            )
            Box(Modifier.size(6.dp))
        }
        Text(
            text = label,
            style = type.titleSmall,
            color = tint,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color? = null,
    tint: Color? = null,
    sizeDp: Int = 40,
) {
    val palette = NimbusThemeValues.palette
    val interaction = remember { MutableInteractionSource() }
    // 48dp touch target with the same visual footprint.
    val visual = sizeDp.dp
    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .pressScale(interaction),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(visual)
                .clip(CircleShape)
                .background(container ?: palette.surfaceAlt),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint ?: palette.ink,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
fun BigPasteField(
    value: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Paste a link to get started",
    hint: (@Composable () -> Unit)? = null,
    textStyle: TextStyle? = null,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    androidx.compose.foundation.layout.Column(
        modifier = modifier
            .clip(RoundedCornerShape(28.dp))
            .background(palette.surface)
            .padding(4.dp),
    ) {
        androidx.compose.foundation.text.BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle = (textStyle ?: type.title).copy(color = palette.ink),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(palette.mintDeep),
            modifier = Modifier
                .height(96.dp)
                .padding(16.dp),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = type.body,
                            color = palette.inkFaint,
                        )
                    }
                    inner()
                }
            },
        )
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) { hint?.invoke() }
            PillButton(
                label = "Fetch",
                icon = Icons.AutoMirrored.Rounded.CallMade,
                onClick = onSubmit,
                compact = true,
                enabled = value.isNotBlank(),
            )
        }
    }
}
