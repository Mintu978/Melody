package com.example.ui.components

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.YOUTUBE_ID_REGEX

/**
 * Callback interface invoked on the Android main thread by the embedded YouTube IFrame player.
 */
interface YouTubePlayerCallbacks {
    fun onReady()
    fun onStateChange(isPlaying: Boolean, isEnded: Boolean, isBuffering: Boolean)
    fun onTimeUpdate(positionMs: Long, durationMs: Long)
    fun onError(message: String)
}

/**
 * Imperative controller for the single shared YouTube IFrame WebView instance
 * (keeps memory footprint tiny for 1GB RAM devices).
 */
@Stable
class YouTubePlayerController {
    private var webView: WebView? = null
    private var isReady = false
    private var pendingVideoId: String? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    internal fun attach(view: WebView) {
        webView = view
    }

    internal fun markReady() {
        isReady = true
        val pending = pendingVideoId
        if (pending != null) {
            pendingVideoId = null
            loadVideo(pending)
        }
    }

    fun loadVideo(videoId: String) {
        val clean = videoId.trim()
        if (!YOUTUBE_ID_REGEX.matches(clean)) return
        mainHandler.post {
            if (!isReady || webView == null) {
                pendingVideoId = clean
                return@post
            }
            webView?.evaluateJavascript("window.melodyYtLoad('$clean');", null)
        }
    }

    fun play() {
        mainHandler.post {
            webView?.evaluateJavascript("window.melodyYtPlay();", null)
        }
    }

    fun pause() {
        mainHandler.post {
            webView?.evaluateJavascript("window.melodyYtPause();", null)
        }
    }

    fun seekTo(positionMs: Long) {
        val sec = (positionMs / 1000.0).coerceAtLeast(0.0)
        mainHandler.post {
            webView?.evaluateJavascript("window.melodyYtSeek($sec);", null)
        }
    }

    fun destroy() {
        mainHandler.post {
            pendingVideoId = null
            isReady = false
            webView?.apply {
                loadUrl("about:blank")
                stopLoading()
                removeAllViews()
                destroy()
            }
            webView = null
        }
    }
}

private class MelodyYouTubeJsBridge(
    private val controller: YouTubePlayerController,
    private val callbacks: YouTubePlayerCallbacks,
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onReady() {
        mainHandler.post {
            controller.markReady()
            callbacks.onReady()
        }
    }

    @JavascriptInterface
    fun onStateChange(stateCode: Int) {
        // YT.PlayerState: -1 unstarted, 0 ended, 1 playing, 2 paused, 3 buffering, 5 cued
        val isPlaying = stateCode == 1
        val isEnded = stateCode == 0
        val isBuffering = stateCode == 3
        mainHandler.post {
            callbacks.onStateChange(isPlaying = isPlaying, isEnded = isEnded, isBuffering = isBuffering)
        }
    }

    @JavascriptInterface
    fun onTimeUpdate(currentSec: Double, durationSec: Double) {
        val posMs = (currentSec.coerceAtLeast(0.0) * 1000.0).toLong()
        val durMs = (durationSec.coerceAtLeast(0.0) * 1000.0).toLong()
        mainHandler.post {
            callbacks.onTimeUpdate(positionMs = posMs, durationMs = durMs)
        }
    }

    @JavascriptInterface
    fun onError(code: Int) {
        val msg = when (code) {
            2 -> "Invalid YouTube video ID."
            5 -> "HTML5 player error — try another track."
            100 -> "Video not found or removed."
            101, 150 -> "This video is restricted from embedded playback."
            else -> "YouTube playback error ($code)."
        }
        mainHandler.post {
            callbacks.onError(msg)
        }
    }
}

private fun buildYouTubeIFrameHtml(): String = """
<!DOCTYPE html>
<html>
<head>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
<style>
  html, body, #player { margin: 0; padding: 0; width: 100%; height: 100%; background: #000; overflow: hidden; }
</style>
</head>
<body>
<div id="player"></div>
<script src="https://www.youtube.com/iframe_api"></script>
<script>
  var player = null;
  var pollTimer = null;
  var queuedVideo = null;

  function startPolling() {
    if (pollTimer) clearInterval(pollTimer);
    pollTimer = setInterval(function() {
      try {
        if (player && typeof player.getCurrentTime === 'function') {
          var t = Number(player.getCurrentTime()) || 0;
          var d = Number(player.getDuration()) || 0;
          if (window.MelodyYT) window.MelodyYT.onTimeUpdate(t, d);
        }
      } catch (e) {}
    }, 350);
  }

  function onYouTubeIframeAPIReady() {
    player = new YT.Player('player', {
      width: '100%',
      height: '100%',
      host: 'https://www.youtube-nocookie.com',
      playerVars: {
        playsinline: 1,
        controls: 0,
        modestbranding: 1,
        rel: 0,
        iv_load_policy: 3,
        fs: 0,
        origin: 'https://www.youtube-nocookie.com'
      },
      events: {
        onReady: function() {
          if (window.MelodyYT) window.MelodyYT.onReady();
          startPolling();
          if (queuedVideo) {
            var vid = queuedVideo;
            queuedVideo = null;
            player.loadVideoById(vid);
          }
        },
        onStateChange: function(ev) {
          if (window.MelodyYT) window.MelodyYT.onStateChange(ev.data);
        },
        onError: function(ev) {
          if (window.MelodyYT) window.MelodyYT.onError(ev.data);
        }
      }
    });
  }

  window.melodyYtLoad = function(videoId) {
    if (!/^[a-zA-Z0-9_\-]{6,20}$/.test(videoId)) return;
    if (player && typeof player.loadVideoById === 'function') {
      player.loadVideoById(videoId);
    } else {
      queuedVideo = videoId;
    }
  };
  window.melodyYtPlay = function() {
    if (player && typeof player.playVideo === 'function') player.playVideo();
  };
  window.melodyYtPause = function() {
    if (player && typeof player.pauseVideo === 'function') player.pauseVideo();
  };
  window.melodyYtSeek = function(sec) {
    if (player && typeof player.seekTo === 'function') player.seekTo(sec, true);
  };
</script>
</body>
</html>
""".trimIndent()

/**
 * Single shared WebView host for audio-focused YouTube IFrame API playback.
 * Placed at the root shell so audio continues seamlessly across tabs and when minimized.
 * Keeps `allowFileAccess = false` and `allowContentAccess = false`, and only allows
 * YouTube HTTPS origins.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeAudioPlayerHost(
    controller: YouTubePlayerController,
    callbacks: YouTubePlayerCallbacks,
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    val html = remember { buildYouTubeIFrameHtml() }

    DisposableEffect(controller) {
        onDispose { controller.destroy() }
    }

    Box(
        modifier = if (visible) {
            modifier.background(Color.Black)
        } else {
            Modifier.size(1.dp)
        }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val bridge = MelodyYouTubeJsBridge(controller, callbacks)
                WebView(ctx).apply {
                    setBackgroundColor(android.graphics.Color.BLACK)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val host = request?.url?.host.orEmpty().lowercase()
                            val isHttps = request?.url?.scheme.equals("https", ignoreCase = true)
                            val allowed = isHttps && (
                                host.endsWith("youtube.com") ||
                                    host.endsWith("youtube-nocookie.com") ||
                                    host.endsWith("ytimg.com") ||
                                    host.endsWith("googlevideo.com")
                                )
                            return !allowed
                        }
                    }
                    addJavascriptInterface(bridge, "MelodyYT")
                    controller.attach(this)
                    loadDataWithBaseURL(
                        "https://www.youtube-nocookie.com",
                        html,
                        "text/html",
                        "utf-8",
                        null,
                    )
                }
            },
        )
    }
}
