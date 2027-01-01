package com.example.ui.screens

import android.annotation.SuppressLint
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.FreeSourceResolver
import com.example.ui.components.GlassBadge
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianVoid

data class YouTubePlayerTarget(
    val videoId: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val watchUrl: String
)

private val SAFE_YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubePlayerScreen(
    target: YouTubePlayerTarget,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val safeVideoId = remember(target.videoId) {
        if (SAFE_YOUTUBE_ID_REGEX.matches(target.videoId)) target.videoId else ""
    }
    var embedErrorCode by remember(safeVideoId) { mutableStateOf<Int?>(null) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val handleBack = {
        if (customFullscreenView != null) {
            customViewCallback?.onCustomViewHidden()
            customFullscreenView = null
            customViewCallback = null
        } else {
            onClose()
        }
    }

    BackHandler { handleBack() }

    val embedHtml = remember(safeVideoId) {
        """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
          <meta name="referrer" content="strict-origin-when-cross-origin">
          <style>
            * { margin: 0; padding: 0; box-sizing: border-box; }
            html, body { width: 100%; height: 100%; background: #000000; overflow: hidden; }
            #player { position: fixed; top: 0; left: 0; width: 100%; height: 100%; border: 0; }
          </style>
        </head>
        <body>
          <div id="player"></div>
          <script>
            var tag = document.createElement('script');
            tag.src = "https://www.youtube.com/iframe_api";
            var firstScriptTag = document.getElementsByTagName('script')[0];
            firstScriptTag.parentNode.insertBefore(tag, firstScriptTag);
            var player;
            function onYouTubeIframeAPIReady() {
              player = new YT.Player('player', {
                videoId: '$safeVideoId',
                host: 'https://www.youtube-nocookie.com',
                playerVars: {
                  autoplay: 1,
                  playsinline: 1,
                  rel: 0,
                  modestbranding: 1,
                  fs: 1,
                  iv_load_policy: 3
                },
                events: {
                  onError: function(event) {
                    if (window.DabbaPlayerBridge && window.DabbaPlayerBridge.onPlayerError) {
                      window.DabbaPlayerBridge.onPlayerError(event.data);
                    }
                  }
                }
              });
            }
          </script>
        </body>
        </html>
        """.trimIndent()
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                customViewCallback?.onCustomViewHidden()
                webViewRef?.apply {
                    stopLoading()
                    loadUrl("about:blank")
                    removeAllViews()
                    destroy()
                }
                webViewRef = null
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("youtube_player_screen")
    ) {
        if (safeVideoId.isNotEmpty() && embedErrorCode == null) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setBackgroundColor(android.graphics.Color.BLACK)
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            mediaPlaybackRequiresUserGesture = false
                            loadWithOverviewMode = true
                            useWideViewPort = true
                            cacheMode = WebSettings.LOAD_DEFAULT
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        }
                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onPlayerError(code: Int) {
                                    post { embedErrorCode = code }
                                }
                            },
                            "DabbaPlayerBridge"
                        )
                        webChromeClient = object : WebChromeClient() {
                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                if (view != null) {
                                    customFullscreenView = view
                                    customViewCallback = callback
                                }
                            }

                            override fun onHideCustomView() {
                                customFullscreenView = null
                                customViewCallback = null
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val targetUri = request?.url?.toString().orEmpty()
                                val isAllowedEmbed = targetUri.contains("youtube.com/embed") ||
                                    targetUri.contains("youtube-nocookie.com/embed")
                                return if (isAllowedEmbed) {
                                    false
                                } else {
                                    if (targetUri.startsWith("https://")) {
                                        FreeSourceResolver.openExternalSource(ctx, targetUri)
                                    }
                                    true
                                }
                            }
                        }
                        loadDataWithBaseURL(
                            "https://www.youtube-nocookie.com",
                            embedHtml,
                            "text/html",
                            "UTF-8",
                            null
                        )
                        webViewRef = this
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 68.dp)
            )
        } else {
            // Friendly fallback when a publisher disables embedded playback on a specific video
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(ObsidianVoid.copy(alpha = 0.92f))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GlassBadge(text = "Official Restriction", accent = ElectricCyan)
                Text(
                    text = "This official episode restricts embedded playback inside third-party apps.",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Tap below to watch it immediately in the official YouTube app for free.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = { FreeSourceResolver.openExternalSource(context, target.watchUrl) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = ObsidianVoid
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("youtube_fallback_open_button")
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open on YouTube", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Custom HTML5 fullscreen overlay when user taps fullscreen inside YouTube player
        if (customFullscreenView != null) {
            AndroidView(
                factory = { customFullscreenView!! },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Sleek Liquid Glass top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .background(ObsidianVoid.copy(alpha = 0.84f))
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = handleBack,
                    modifier = Modifier.testTag("youtube_player_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Close video player",
                        tint = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = target.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = target.subtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        GlassBadge(text = target.badge, accent = NeonEmerald)
                    }
                }
                IconButton(
                    onClick = { FreeSourceResolver.openExternalSource(context, target.watchUrl) },
                    modifier = Modifier.testTag("youtube_player_open_external")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = "Open in YouTube app",
                        tint = ElectricCyan
                    )
                }
            }
        }
    }
}
