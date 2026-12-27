package com.example.ui.components

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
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

private const val YT_TAG = "YouTubePlayerHost"

/**
 * Valid HTTPS package-based embedder origin sent as HTTP `Referer` so YouTube's
 * 2025/2026 IFrame security policy accepts playback inside Android WebView (avoids Error 153).
 */
private const val MELODY_EMBED_ORIGIN = "https://com.aistudio.melody.vkwzra"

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
    private var isPageLoaded = false
    private var pendingVideoId: String? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    internal fun attach(view: WebView) {
        webView = view
    }

    internal fun markPageLoaded() {
        isPageLoaded = true
        val pending = pendingVideoId
        if (pending != null) {
            pendingVideoId = null
            loadVideo(pending)
        }
    }

    internal fun markReady() {
        isPageLoaded = true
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
            if (!isPageLoaded || webView == null) {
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
            isPageLoaded = false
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
        Log.w(YT_TAG, "YouTube player reported error code: $code")
        val msg = when (code) {
            2 -> "Invalid YouTube video ID."
            5 -> "HTML5 player error — try another track."
            100 -> "Video not found or removed."
            101, 150, 153 -> "This video is restricted from embedded playback."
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
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
<meta name="referrer" content="strict-origin-when-cross-origin">
<style>
  html, body, #player, iframe { margin: 0; padding: 0; width: 100%; height: 100%; background: #000; border: 0; overflow: hidden; }
</style>
</head>
<body>
<div id="player"></div>
<script>
  var player = null;
  var pollTimer = null;
  var queuedVideo = null;
  var currentVideoId = null;
  var apiLoaded = false;
  var originUrl = '$MELODY_EMBED_ORIGIN';

  function ensureAudible() {
    try {
      if (player) {
        if (typeof player.unMute === 'function') player.unMute();
        if (typeof player.setVolume === 'function') player.setVolume(100);
      }
    } catch (e) {}
  }

  function startPolling() {
    if (pollTimer) clearInterval(pollTimer);
    pollTimer = setInterval(function() {
      try {
        if (player && typeof player.getCurrentTime === 'function') {
          var t = Number(player.getCurrentTime()) || 0;
          var d = Number(player.getDuration()) || 0;
          var st = typeof player.getPlayerState === 'function' ? player.getPlayerState() : -1;
          if (window.MelodyYT) {
            window.MelodyYT.onTimeUpdate(t, d);
            if (st === 1) window.MelodyYT.onStateChange(1);
          }
        }
      } catch (e) {}
    }, 350);
  }

  function buildEmbedUrl(videoId) {
    return 'https://www.youtube.com/embed/' + encodeURIComponent(videoId)
      + '?enablejsapi=1&autoplay=1&playsinline=1&controls=1&rel=0&modestbranding=1&iv_load_policy=3&origin='
      + encodeURIComponent(originUrl);
  }

  function attachYtPlayer(iframe) {
    if (!window.YT || !window.YT.Player || !iframe) return;
    player = new YT.Player(iframe, {
      events: {
        onReady: function() {
          ensureAudible();
          if (window.MelodyYT) window.MelodyYT.onReady();
          startPolling();
          try { player.playVideo(); } catch (e) {}
        },
        onStateChange: function(ev) {
          if (ev.data === 1 || ev.data === 3) {
            ensureAudible();
          } else if (ev.data === 5) {
            ensureAudible();
            try { player.playVideo(); } catch (e) {}
          }
          if (window.MelodyYT) window.MelodyYT.onStateChange(ev.data);
        },
        onError: function(ev) {
          if (window.MelodyYT) window.MelodyYT.onError(ev.data);
        }
      }
    });
  }

  function mountVideo(videoId) {
    currentVideoId = videoId;
    var hostDiv = document.getElementById('player');
    if (!hostDiv) return;

    var existing = document.getElementById('melody-yt-frame');
    if (existing && player && typeof player.loadVideoById === 'function') {
      try {
        player.loadVideoById({ videoId: videoId, startSeconds: 0 });
        ensureAudible();
        player.playVideo();
        return;
      } catch (e) {}
    }

    if (existing && existing.getAttribute('data-vid') === videoId && apiLoaded) {
      if (!player) attachYtPlayer(existing);
      return;
    }

    player = null;
    hostDiv.innerHTML = '';
    var iframe = document.createElement('iframe');
    iframe.id = 'melody-yt-frame';
    iframe.setAttribute('data-vid', videoId);
    iframe.width = '100%';
    iframe.height = '100%';
    iframe.setAttribute('frameborder', '0');
    iframe.setAttribute('referrerpolicy', 'strict-origin-when-cross-origin');
    iframe.setAttribute('allow', 'accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share');
    iframe.setAttribute('allowfullscreen', '1');
    iframe.src = buildEmbedUrl(videoId);
    hostDiv.appendChild(iframe);

    if (apiLoaded && window.YT && window.YT.Player) {
      attachYtPlayer(iframe);
    }
  }

  window.onYouTubeIframeAPIReady = function() {
    apiLoaded = true;
    var vid = queuedVideo || currentVideoId;
    queuedVideo = null;
    if (vid) {
      var existing = document.getElementById('melody-yt-frame');
      if (existing && existing.getAttribute('data-vid') === vid && !player) {
        attachYtPlayer(existing);
      } else {
        mountVideo(vid);
      }
    }
  };

  window.melodyYtLoad = function(videoId) {
    if (!/^[a-zA-Z0-9_\-]{6,20}$/.test(videoId)) return;
    if (!apiLoaded) queuedVideo = videoId;
    mountVideo(videoId);
  };
  window.melodyYtPlay = function() {
    if (player && typeof player.playVideo === 'function') {
      ensureAudible();
      player.playVideo();
    } else if (currentVideoId) {
      mountVideo(currentVideoId);
    }
  };
  window.melodyYtPause = function() {
    if (player && typeof player.pauseVideo === 'function') player.pauseVideo();
  };
  window.melodyYtSeek = function(sec) {
    if (player && typeof player.seekTo === 'function') player.seekTo(sec, true);
  };
</script>
<script src="https://www.youtube.com/iframe_api" async></script>
</body>
</html>
""".trimIndent()

/**
 * Single shared WebView host for audio-focused YouTube IFrame API playback.
 * Uses a valid package-based HTTPS Referer/origin (`https://com.aistudio.melody.vkwzra`)
 * and `referrerpolicy="strict-origin-when-cross-origin"` to avoid YouTube Error 153.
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
            modifier.size(width = 240.dp, height = 135.dp)
        }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val bridge = MelodyYouTubeJsBridge(controller, callbacks)
                WebView(ctx).apply {
                    setBackgroundColor(android.graphics.Color.BLACK)
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    webChromeClient = object : WebChromeClient() {
                        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                            if (consoleMessage != null) {
                                Log.d(
                                    YT_TAG,
                                    "[JS ${consoleMessage.messageLevel()}] ${consoleMessage.message()}",
                                )
                            }
                            return super.onConsoleMessage(consoleMessage)
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            controller.markPageLoaded()
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?,
                        ) {
                            super.onReceivedError(view, request, error)
                            if (request?.isForMainFrame == true) {
                                Log.w(YT_TAG, "WebView error: ${error?.description}")
                                callbacks.onError("YouTube player failed to load.")
                            }
                        }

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
                    onResume()
                    resumeTimers()
                    loadDataWithBaseURL(
                        MELODY_EMBED_ORIGIN,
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
