package com.nimbus.downloader.ui.browser

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.nimbus.downloader.core.designsystem.components.RoundIconButton
import com.nimbus.downloader.core.designsystem.theme.NimbusThemeValues
import com.nimbus.downloader.ui.SharedLinkBus

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen() {
    val palette = NimbusThemeValues.palette
    val type = NimbusThemeValues.type
    var address by remember { mutableStateOf("https://www.gnu.org/software/wget/") }
    var loadedUrl by remember { mutableStateOf("") }
    var webView by remember { mutableStateOf<WebView?>(null) }
    val context = LocalContext.current

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = { webView?.goBack() },
            )
            RoundIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "Forward",
                onClick = { webView?.goForward() },
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.surface),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = address,
                    onValueChange = { address = it },
                    singleLine = true,
                    textStyle = type.bodySmall.copy(color = palette.ink),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    cursorBrush = SolidColor(palette.mintDeep),
                )
            }
            RoundIconButton(
                icon = Icons.Rounded.Refresh,
                contentDescription = "Reload",
                onClick = {
                    val target = address.trim()
                    if (target.startsWith("http")) {
                        loadedUrl = target
                        if (webView?.url == target) webView?.reload() else webView?.loadUrl(target)
                    }
                },
            )
        }

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun doUpdateVisitedHistory(
                            view: WebView,
                            url: String?,
                            isReload: Boolean,
                        ) {
                            url?.let {
                                address = it
                                loadedUrl = it
                                SharedLinkBus.push(it)
                            }
                        }
                    }
                    setDownloadListener { url, _, _, _, _ ->
                        SharedLinkBus.push(url)
                        android.widget.Toast
                            .makeText(ctx, "Link sent to Nimbus queue", android.widget.Toast.LENGTH_SHORT)
                            .show()
                    }
                    if (address.startsWith("http")) {
                        loadedUrl = address
                        loadUrl(address)
                    }
                }.also { webView = it }
            },
            update = { view ->
                val target = address.trim()
                if (target.startsWith("http") && target != loadedUrl && view.url == null) {
                    loadedUrl = target
                    view.loadUrl(target)
                }
            },
        )
    }
}
