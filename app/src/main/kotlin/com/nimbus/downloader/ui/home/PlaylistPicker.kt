package com.nimbus.downloader.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.nimbus.downloader.core.designsystem.components.GhostButton
import com.nimbus.downloader.core.designsystem.components.PillButton
import com.nimbus.downloader.core.designsystem.format.Format
import com.nimbus.downloader.core.designsystem.theme.NimbusThemeValues
import com.nimbus.downloader.core.domain.model.PlaylistEntry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistPickerSheet(
    entries: List<PlaylistEntry>,
    onDismiss: () -> Unit,
    onAdd: (List<PlaylistEntry>) -> Unit,
) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    var selected by remember(entries) { mutableStateOf(entries.associate { it.id to true }) }
    val selectedCount = selected.values.count { it }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Playlist",
                        style = type.headline,
                        color = palette.ink,
                    )
                    Text(
                        text = "${entries.size} videos found — pick what to queue",
                        style = type.bodySmall,
                        color = palette.inkMuted,
                    )
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GhostButton(
                    label = "Select all",
                    onClick = { selected = entries.associate { it.id to true } },
                )
                GhostButton(
                    label = "Clear",
                    onClick = { selected = entries.associate { it.id to false } },
                )
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(entries, key = { it.id }) { entry ->
                    val checked = selected[entry.id] == true
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { selected = selected + (entry.id to !checked) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = if (checked) Icons.Rounded.Check else Icons.Rounded.PlaylistPlay,
                            contentDescription = null,
                            tint = if (checked) palette.mintDeep else palette.inkFaint,
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = entry.title,
                                style = type.titleSmall,
                                color = palette.ink,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                            entry.durationSeconds?.let {
                                Text(
                                    text = Format.eta(it),
                                    style = type.label,
                                    color = palette.inkFaint,
                                )
                            }
                        }
                    }
                }
            }
            PillButton(
                label = if (selectedCount == 1) "Add 1 video" else "Add $selectedCount videos",
                enabled = selectedCount > 0,
                expand = true,
                onClick = {
                    onAdd(entries.filter { selected[it.id] == true })
                },
            )
        }
    }
}
