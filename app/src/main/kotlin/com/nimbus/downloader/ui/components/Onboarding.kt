package com.nimbus.downloader.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Security
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.nimbus.downloader.core.designsystem.components.IconTile
import com.nimbus.downloader.core.designsystem.components.PillButton
import com.nimbus.downloader.core.designsystem.components.SoftCard
import com.nimbus.downloader.core.designsystem.theme.NimbusThemeValues
import kotlinx.coroutines.launch

private data class OnboardingPage(
    val icon: ImageVector,
    val title: String,
    val body: String,
)

private val pages = listOf(
    OnboardingPage(
        icon = Icons.Rounded.Link,
        title = "Drop in any link",
        body = "Paste, share, or browse — Nimbus detects video pages, direct files, and magnet links, then queues them instantly.",
    ),
    OnboardingPage(
        icon = Icons.Rounded.Bolt,
        title = "Fast and resumable",
        body = "Downloads split across parallel connections, survive crashes, and verify checksums when you provide one.",
    ),
    OnboardingPage(
        icon = Icons.Rounded.Security,
        title = "Yours, and only yours",
        body = "No ads, no accounts, no telemetry. Optional biometric lock keeps your library private.",
    ),
)

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) { index ->
            val page = pages[index]
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                IconTile(
                    icon = page.icon,
                    container = if (index == 0) palette.mintContainer
                    else if (index == 1) palette.lavenderContainer
                    else palette.skyContainer,
                    tint = if (index == 0) palette.mintDeep
                    else if (index == 1) palette.lavenderDeep
                    else palette.skyDeep,
                    size = 96.dp,
                    iconSize = 44.dp,
                )
                Box(Modifier.height(24.dp))
                androidx.compose.material3.Text(
                    text = page.title,
                    style = type.headline,
                    color = palette.ink,
                )
                Box(Modifier.height(10.dp))
                androidx.compose.material3.Text(
                    text = page.body,
                    style = type.body,
                    color = palette.inkMuted,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(pages.size) { index ->
                val active = pagerState.currentPage == index
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(if (active) 10.dp else 8.dp)
                        .graphicsLayer { alpha = if (active) 1f else 0.4f }
                        .clip(CircleShape)
                        .background(if (active) palette.mintDeep else palette.inkFaint),
                )
            }
        }

        PillButton(
            label = if (pagerState.currentPage == pages.lastIndex) "Get started" else "Next",
            onClick = {
                if (pagerState.currentPage == pages.lastIndex) {
                    onDone()
                } else {
                    scope.launch {
                        pagerState.animateScrollToPage(pagerState.currentPage + 1)
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            expand = true,
        )
    }
}
