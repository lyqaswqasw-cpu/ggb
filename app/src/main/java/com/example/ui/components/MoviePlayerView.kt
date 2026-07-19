package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import android.util.Log
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.ui.MainViewModel
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.ui.PlayerView
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun Modifier.localTvFocusable(
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(8.dp),
    glowColor: Color = GoldGlow,
    onClick: (() -> Unit)? = null
): Modifier = this.composed {
    var isFocused by remember { mutableStateOf(false) }
    
    var modifier = this
        .onFocusChanged { isFocused = it.isFocused }
        .focusable()
        .border(
            width = if (isFocused) 2.5.dp else 0.dp,
            color = if (isFocused) glowColor else Color.Transparent,
            shape = shape
        )
        .graphicsLayer {
            scaleX = if (isFocused) 1.06f else 1.0f
            scaleY = if (isFocused) 1.06f else 1.0f
        }

    if (onClick != null) {
        modifier = modifier
            .clickable { onClick() }
            .onKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown && 
                    (keyEvent.key == Key.Enter || keyEvent.key == Key.DirectionCenter || keyEvent.key == Key.NumPadEnter)) {
                    onClick()
                    true
                } else {
                    false
                }
            }
    }
    modifier
}

@OptIn(UnstableApi::class)
@Composable
fun MoviePlayerView(
    streamUrl: String,
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    autoLandscape: Boolean = false,
    userAgent: String = "",
    viewModel: MainViewModel? = null
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    
    // Physical back button closes the video player
    BackHandler(enabled = true) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onClose()
    }

    // UI States
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var showControls by remember { mutableStateOf(true) }
    var progressMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var bufferMs by remember { mutableLongStateOf(0L) }
    var playerAspectRatioMode by remember { mutableStateOf("16_9") }
    var isMuted by remember { mutableStateOf(false) }

    // Screen View orientation management
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    var isManualFullScreen by remember { mutableStateOf(false) }
    var isDrawerOpen by remember { mutableStateOf(false) }
    val isFullScreenMode = isLandscape || isManualFullScreen

    LaunchedEffect(Unit) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        isManualFullScreen = true
    }

    // Auto format fallbacks
    var attemptState by remember { mutableStateOf(0) } // 0: .mkv, 1: .mp4, 2: .m3u8
    var hasStartedPlaying by remember { mutableStateOf(false) }

    // Formatted stream link according to attempt stage
    val activeUrl = remember(streamUrl, attemptState) {
        val lastSlash = streamUrl.lastIndexOf('/')
        val dotIndex = streamUrl.lastIndexOf('.')
        val baseUrl = if (dotIndex > lastSlash && dotIndex != -1) {
            val ext = streamUrl.substring(dotIndex)
            if (ext.length in 3..5) streamUrl.substring(0, dotIndex) else streamUrl
        } else {
            streamUrl
        }

        when (attemptState) {
            0 -> if (baseUrl.endsWith(".mkv", true)) baseUrl else "$baseUrl.mkv"
            1 -> if (baseUrl.endsWith(".mp4", true)) baseUrl else "$baseUrl.mp4"
            2 -> if (baseUrl.endsWith(".m3u8", true)) baseUrl else "$baseUrl.m3u8"
            else -> streamUrl
        }
    }

    // Dynamically manage full-screen system bars (Hide on full-screen, show on portrait upper mode)
    LaunchedEffect(isFullScreenMode) {
        activity?.window?.let { window ->
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (isFullScreenMode) {
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Restore orientation when player exits
    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = if (autoLandscape) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            activity?.window?.let { window ->
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Initialize ExoPlayer
    val exoPlayer = remember {
        val okHttpClient = okhttp3.OkHttpClient.Builder()
            .proxy(java.net.Proxy.NO_PROXY)
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .build()
            
        val httpDataSourceFactory = androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(okHttpClient)
            
        val finalUserAgent = if (userAgent.isNotEmpty()) userAgent else "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/110.0.0.0 Safari/537.36"
        httpDataSourceFactory.setUserAgent(finalUserAgent)
        
        val mediaSourceFactory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(context)
            .setDataSourceFactory(httpDataSourceFactory)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                1500,   // minBufferMs - lower for faster launch
                8000,   // maxBufferMs
                500,    // bufferForPlaybackMs - Extremely fast startup
                1000    // bufferForPlaybackAfterRebufferMs
            )
            .build()

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .build().apply {
                playWhenReady = true
                repeatMode = Player.REPEAT_MODE_OFF
            }
    }

    var isPlayerReleased by remember { mutableStateOf(false) }

    val playerView = remember {
        PlayerView(context).apply {
            useController = false
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
    }

    // Load active video URI
    LaunchedEffect(activeUrl) {
        if (!isPlayerReleased) {
            Log.d("MoviePlayerView", "Loading URI ($attemptState): $activeUrl")
            val mediaItem = MediaItem.fromUri(Uri.parse(activeUrl))
            exoPlayer.setMediaItem(mediaItem)
            exoPlayer.prepare()
            isBuffering = true
            playbackError = null
        }
    }

    // Auto format fallback monitor
    LaunchedEffect(attemptState, hasStartedPlaying) {
        if (!hasStartedPlaying && attemptState < 2) {
            delay(5000L)
            if (!hasStartedPlaying && !isPlayerReleased) {
                Log.d("MoviePlayerView", "Format $attemptState timed out, trying next fallback extension")
                attemptState++
            }
        }
    }

    // Listen to players playback state
    DisposableEffect(exoPlayer) {
        playerView.player = exoPlayer
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    isBuffering = false
                    hasStartedPlaying = true
                    playbackError = null
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                }
            }

            override fun onIsPlayingChanged(isPlayingChanged: Boolean) {
                isPlaying = isPlayingChanged
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e("MoviePlayerView", "Player Exception: ${error.errorCode} | ${error.message}")
                if (!hasStartedPlaying && attemptState < 2) {
                    attemptState++
                } else {
                    playbackError = "حدث خطأ أثناء تشغيل الفيديو أو الرابط غير متاح حالياً."
                    isBuffering = false
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            isPlayerReleased = true
            playerView.player = null
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Sychronous Progress Tracker
    LaunchedEffect(isPlaying) {
        while (isPlaying && !isPlayerReleased) {
            try {
                progressMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                bufferMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
            } catch (e: Exception) {
                break
            }
            delay(1000L)
        }
    }

    // Landscape Auto-Hide controls mechanism
    LaunchedEffect(showControls) {
        if (showControls && isFullScreenMode) {
            delay(6000L)
            showControls = false
        }
    }

    // Wake up controls on D-pad input for TV screens
    val wakeControlsModifier = Modifier.onKeyEvent { keyEvent ->
        if (!showControls) {
            showControls = true
            true
        } else {
            false
        }
    }

    if (isFullScreenMode) {
        // --- 1. LANDSCAPE/TV FULL SCREEN MODE (صورة كاملة للشاشة) ---
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
                .then(wakeControlsModifier)
                .testTag("movie_video_player")
        ) {
            // Player View Render
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { showControls = !showControls })
                    },
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { playerView },
                    update = { view ->
                        view.resizeMode = when (playerAspectRatioMode) {
                            "16_9" -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                            "fill" -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL
                            else -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    },
                    modifier = Modifier.then(
                        if (playerAspectRatioMode == "16_9") Modifier.aspectRatio(16f / 9f) else Modifier.fillMaxSize()
                    )
                )
            }

            // Dark subtle gradients
            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn(tween(250)),
                exit = fadeOut(tween(250))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.85f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.85f)
                                )
                            )
                        )
                )
            }

            // Loading state spinner
            if (isBuffering && playbackError == null) {
                CircularProgressIndicator(
                    color = GoldGlow,
                    strokeWidth = 4.dp,
                    modifier = Modifier.size(54.dp).align(Alignment.Center)
                )
            }

            // Playback errors layout
            if (playbackError != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MidnightGrey),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.widthIn(max = 420.dp).padding(16.dp).align(Alignment.Center)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = LoopRed, modifier = Modifier.size(48.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(playbackError!!, color = Color.White, fontSize = 12.sp, textAlign = TextAlign.Center)
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                playbackError = null
                                if (!isPlayerReleased) {
                                    exoPlayer.prepare()
                                    exoPlayer.play()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = LoopRed),
                            modifier = Modifier.localTvFocusable(shape = RoundedCornerShape(8.dp))
                        ) {
                            Text("إعادة المحاولة", color = Color.White)
                        }
                    }
                }
            }

            // A. TOP CONTROLS BAR (Landscape)
            AnimatedVisibility(
                visible = showControls,
                enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = {
                                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                onClose()
                            },
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                                .localTvFocusable(shape = CircleShape)
                        ) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "رجوع", tint = Color.White)
                        }
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("المكتبة", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(Icons.Default.ChevronLeft, contentDescription = null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (streamUrl.contains("/movie/")) "الأفلام" else "المسلسلات", color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(Icons.Default.ChevronLeft, contentDescription = null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(title, color = GoldGlow, fontSize = 12.sp, fontWeight = FontWeight.Black)
                        }
                        Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // B. BOTTOM CONTROLS & HUD BAR (Landscape)
            AnimatedVisibility(
                visible = showControls,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)
                ) {
                    // Central Symmetrical Controllers Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        // Aspect Ratio Toggle
                        IconButton(
                            onClick = {
                                playerAspectRatioMode = if (playerAspectRatioMode == "16_9") "fill" else "16_9"
                            },
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                                .size(44.dp)
                                .localTvFocusable(shape = CircleShape)
                        ) {
                            Icon(
                                imageVector = if (playerAspectRatioMode == "16_9") Icons.Default.Tv else Icons.Default.Fullscreen,
                                contentDescription = "أبعاد الفيديو",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(44.dp))

                        // Rewind 10 Seconds
                        IconButton(
                            onClick = {
                                if (!isPlayerReleased) {
                                    val currentPos = exoPlayer.currentPosition
                                    exoPlayer.seekTo((currentPos - 10000).coerceAtLeast(0L))
                                }
                            },
                            modifier = Modifier
                                .background(Color.White.copy(alpha = 0.08f), CircleShape)
                                .size(48.dp)
                                .localTvFocusable(shape = CircleShape)
                        ) {
                            Icon(Icons.Default.Replay10, contentDescription = "-10s", tint = Color.White, modifier = Modifier.size(24.dp))
                        }

                        Spacer(modifier = Modifier.width(28.dp))

                        // Play/Pause Main Toggle
                        IconButton(
                            onClick = {
                                if (!isPlayerReleased) {
                                    if (isPlaying) exoPlayer.pause() else exoPlayer.play()
                                }
                            },
                            modifier = Modifier
                                .size(64.dp)
                                .background(LoopRed, CircleShape)
                                .localTvFocusable(shape = CircleShape, glowColor = GoldGlow)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "تشغيل",
                                tint = Color.White,
                                modifier = Modifier.size(38.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(28.dp))

                        // Forward 10 Seconds
                        IconButton(
                            onClick = {
                                if (!isPlayerReleased) {
                                    val currentPos = exoPlayer.currentPosition
                                    exoPlayer.seekTo((currentPos + 10000).coerceAtMost(durationMs))
                                }
                            },
                            modifier = Modifier
                                .background(Color.White.copy(alpha = 0.08f), CircleShape)
                                .size(48.dp)
                                .localTvFocusable(shape = CircleShape)
                        ) {
                            Icon(Icons.Default.Forward10, contentDescription = "+10s", tint = Color.White, modifier = Modifier.size(24.dp))
                        }

                        Spacer(modifier = Modifier.width(44.dp))

                        // Mute/Unmute
                        IconButton(
                            onClick = {
                                if (!isPlayerReleased) {
                                    val nextVol = if (exoPlayer.volume > 0f) 0f else 1f
                                    exoPlayer.volume = nextVol
                                    isMuted = nextVol == 0f
                                }
                            },
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                                .size(44.dp)
                                .localTvFocusable(shape = CircleShape)
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                contentDescription = "كتم الصوت",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(24.dp))

                        // Return to portrait/Exit Fullscreen Button
                        IconButton(
                            onClick = {
                                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                isManualFullScreen = false
                            },
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                                .size(44.dp)
                                .localTvFocusable(shape = CircleShape)
                        ) {
                            Icon(Icons.Default.FullscreenExit, contentDescription = "إنهاء ملء الشاشة", tint = GoldGlow, modifier = Modifier.size(20.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Continual Seek Tracker Bar with D-Pad Support
                    if (durationMs > 0) {
                        Column(
                            modifier = Modifier.localTvFocusable(
                                shape = RoundedCornerShape(8.dp),
                                glowColor = GoldGlow,
                                onClick = null
                            ).onKeyEvent { keyEvent ->
                                if (keyEvent.type == KeyEventType.KeyDown) {
                                    when (keyEvent.key) {
                                        Key.DirectionLeft -> {
                                            val nextPos = (progressMs - 10000).coerceAtLeast(0L)
                                            progressMs = nextPos
                                            exoPlayer.seekTo(nextPos)
                                            true
                                        }
                                        Key.DirectionRight -> {
                                            val nextPos = (progressMs + 10000).coerceAtMost(durationMs)
                                            progressMs = nextPos
                                            exoPlayer.seekTo(nextPos)
                                            true
                                        }
                                        else -> false
                                    }
                                } else {
                                    false
                                }
                            }
                        ) {
                            Slider(
                                value = progressMs.toFloat(),
                                onValueChange = { floatVal ->
                                    progressMs = floatVal.toLong()
                                    if (!isPlayerReleased) {
                                        exoPlayer.seekTo(progressMs)
                                    }
                                },
                                valueRange = 0f..durationMs.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = GoldGlow,
                                    activeTrackColor = LoopRed,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(formatTime(progressMs), color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                                Text(formatTime(durationMs), color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    } else {
        // --- 2. PORTRAIT UPPER PLAYER MODE (مشغل علوي مرتب ومريح مع أزرار تحت الفيديو) ---
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(ObsidianBlack)
                .then(wakeControlsModifier)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Video Player Card (مشغل علوي)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(MidnightGrey, RoundedCornerShape(14.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { showControls = !showControls })
                    },
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { playerView },
                    update = { view ->
                        view.resizeMode = when (playerAspectRatioMode) {
                            "16_9" -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                            "fill" -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL
                            else -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Inline Buffering spinner
                if (isBuffering && playbackError == null) {
                    CircularProgressIndicator(
                        color = GoldGlow,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(42.dp)
                    )
                }

                // Close and top titles
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent)
                            )
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            onClose()
                        },
                        modifier = Modifier
                            .size(32.dp)
                            .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                            .localTvFocusable(shape = CircleShape)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = Color.White, modifier = Modifier.size(16.dp))
                    }

                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        textAlign = TextAlign.End
                    )
                }
            }

            // Playback errors layout inside portrait
            if (playbackError != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MidnightGrey),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = LoopRed, modifier = Modifier.size(24.dp))
                        Text(playbackError!!, color = Color.White, fontSize = 10.sp, modifier = Modifier.weight(1f))
                        Button(
                            onClick = {
                                playbackError = null
                                if (!isPlayerReleased) {
                                    exoPlayer.prepare()
                                    exoPlayer.play()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = LoopRed),
                            shape = RoundedCornerShape(6.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.localTvFocusable(shape = RoundedCornerShape(6.dp))
                        ) {
                            Text("محاولة", color = Color.White, fontSize = 10.sp)
                        }
                    }
                }
            }

            // Below the video: Beautiful control deck card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MidnightGrey),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Movie/Series Info headers
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = if (streamUrl.contains("/movie/")) "محتوى الأفلام 🎬" else "محتوى المسلسلات 📺",
                                color = SoftGreyText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = title,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black
                            )
                        }

                        // Play/Pause indicator banner
                        Box(
                            modifier = Modifier
                                .background(
                                    if (isPlaying) LoopRed.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.05f),
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (isPlaying) "جاري التشغيل" else "متوقف مؤقتاً",
                                color = if (isPlaying) LoopRedGlow else SoftGreyText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.05f))

                    // Progress Bar Tracker with remote support
                    if (durationMs > 0) {
                        Column(
                            modifier = Modifier.localTvFocusable(
                                shape = RoundedCornerShape(8.dp),
                                glowColor = GoldGlow,
                                onClick = null
                            ).onKeyEvent { keyEvent ->
                                if (keyEvent.type == KeyEventType.KeyDown) {
                                    when (keyEvent.key) {
                                        Key.DirectionLeft -> {
                                            val nextPos = (progressMs - 10000).coerceAtLeast(0L)
                                            progressMs = nextPos
                                            exoPlayer.seekTo(nextPos)
                                            true
                                        }
                                        Key.DirectionRight -> {
                                            val nextPos = (progressMs + 10000).coerceAtMost(durationMs)
                                            progressMs = nextPos
                                            exoPlayer.seekTo(nextPos)
                                            true
                                        }
                                        else -> false
                                    }
                                } else {
                                    false
                                }
                            }
                        ) {
                            Slider(
                                value = progressMs.toFloat(),
                                onValueChange = { floatVal ->
                                    progressMs = floatVal.toLong()
                                    if (!isPlayerReleased) {
                                        exoPlayer.seekTo(progressMs)
                                    }
                                },
                                valueRange = 0f..durationMs.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = GoldGlow,
                                    activeTrackColor = LoopRed,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.1f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(formatTime(progressMs), color = SoftGreyText, fontSize = 10.sp)
                                Text(formatTime(durationMs), color = SoftGreyText, fontSize = 10.sp)
                            }
                        }
                    }

                    // Symmetrical Action Row (نفس أزرار المشغل بالترتيب)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Aspect Ratio option
                        IconButton(
                            onClick = {
                                playerAspectRatioMode = if (playerAspectRatioMode == "16_9") "fill" else "16_9"
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .background(Color.White.copy(alpha = 0.05f), CircleShape)
                                .localTvFocusable(shape = CircleShape)
                        ) {
                            Icon(
                                imageVector = if (playerAspectRatioMode == "16_9") Icons.Default.Tv else Icons.Default.Fullscreen,
                                contentDescription = "أبعاد الفيديو",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Rewind 10s
                        IconButton(
                            onClick = {
                                if (!isPlayerReleased) {
                                    val currentPos = exoPlayer.currentPosition
                                    exoPlayer.seekTo((currentPos - 10000).coerceAtLeast(0L))
                                }
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .background(Color.White.copy(alpha = 0.05f), CircleShape)
                                .localTvFocusable(shape = CircleShape)
                        ) {
                            Icon(Icons.Default.Replay10, contentDescription = "-10s", tint = Color.White, modifier = Modifier.size(20.dp))
                        }

                        // Primary Play/Pause Toggle Button
                        IconButton(
                            onClick = {
                                if (!isPlayerReleased) {
                                    if (isPlaying) exoPlayer.pause() else exoPlayer.play()
                                }
                            },
                            modifier = Modifier
                                .size(54.dp)
                                .background(LoopRed, CircleShape)
                                .localTvFocusable(shape = CircleShape, glowColor = GoldGlow)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "تشغيل",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        // Forward 10s
                        IconButton(
                            onClick = {
                                if (!isPlayerReleased) {
                                    val currentPos = exoPlayer.currentPosition
                                    exoPlayer.seekTo((currentPos + 10000).coerceAtMost(durationMs))
                                }
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .background(Color.White.copy(alpha = 0.05f), CircleShape)
                                .localTvFocusable(shape = CircleShape)
                        ) {
                            Icon(Icons.Default.Forward10, contentDescription = "+10s", tint = Color.White, modifier = Modifier.size(20.dp))
                        }

                        // Mute toggle
                        IconButton(
                            onClick = {
                                if (!isPlayerReleased) {
                                    val nextVol = if (exoPlayer.volume > 0f) 0f else 1f
                                    exoPlayer.volume = nextVol
                                    isMuted = nextVol == 0f
                                }
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .background(Color.White.copy(alpha = 0.05f), CircleShape)
                                .localTvFocusable(shape = CircleShape)
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                contentDescription = "كتم",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Force Landscape / manual Fullscreen Button
                        IconButton(
                            onClick = {
                                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                isManualFullScreen = true
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .background(Color.White.copy(alpha = 0.05f), CircleShape)
                                .localTvFocusable(shape = CircleShape)
                        ) {
                            Icon(Icons.Default.Fullscreen, contentDescription = "ملء الشاشة", tint = GoldGlow, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // TV Help/Tips Panel
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = LightSlateGrey.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier.background(GoldGlow.copy(alpha = 0.15f), CircleShape).size(28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.SettingsInputAntenna, contentDescription = null, tint = GoldGlow, modifier = Modifier.size(14.dp))
                    }
                    Column {
                        Text(
                            text = "ميزة التحكم السهل عبر شاشات التلفزيون الذكية 📺",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "يمكنك استخدام أزرار يمين/يسار في جهاز التحكم (الريموت) عند تحديد شريط التقدم للتنقل السريع داخل الفيلم.",
                            color = SoftGreyText,
                            fontSize = 9.sp,
                            lineHeight = 12.sp
                        )
                    }
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val seconds = totalSeconds % 60
    val minutes = (totalSeconds / 60) % 60
    val hours = totalSeconds / 3600
    return if (hours > 0) {
        String.format("%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}

private fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

@Composable
fun MovieOrEpisodesDrawer(
    viewModel: MainViewModel?,
    currentStreamUrl: String,
    currentTitle: String,
    onClose: () -> Unit
) {
    if (viewModel == null) return
    
    val episodes by viewModel.episodes.collectAsState()
    val movies by viewModel.movies.collectAsState()
    
    val isSeries = currentStreamUrl.contains("/series/") || episodes.isNotEmpty()
    
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(320.dp)
            .background(Color(0xFF141414))
            .border(width = 1.dp, color = Color.White.copy(alpha = 0.1f))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = Color.White)
            }
            Text(
                text = if (isSeries) "حلقات المسلسل 📺" else "أفلام مقترحة 🎬",
                color = GoldGlow,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        if (isSeries) {
            if (episodes.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("لا توجد حلقات متاحة حالياً", color = Color.White, fontSize = 12.sp)
                }
            } else {
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(episodes.size) { index ->
                        val ep = episodes[index]
                        val isPlaying = ep.title == currentTitle || currentStreamUrl == ep.streamUrl
                        var isFocused by remember { mutableStateOf(false) }
                        
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isFocused = it.isFocused }
                                .focusable()
                                .border(
                                    width = if (isFocused) 2.dp else 1.dp,
                                    color = if (isFocused) GoldGlow else if (isPlaying) LoopRed else Color.White.copy(alpha = 0.05f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    viewModel.startPlaying(ep.streamUrl, ep.title, isLive = false, userAgent = "")
                                    onClose()
                                },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isPlaying) LoopRed.copy(alpha = 0.15f) else Color(0xFF1F1F1F)
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = ep.title,
                                    color = if (isPlaying) LoopRedGlow else Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (ep.duration.isNotEmpty()) {
                                    Text(
                                        text = ep.duration,
                                        color = SoftGreyText,
                                        fontSize = 10.sp,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (movies.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("لا توجد أفلام مقترحة", color = Color.White, fontSize = 12.sp)
                }
            } else {
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(movies.size) { index ->
                        val movie = movies[index]
                        val isPlaying = movie.title == currentTitle || currentStreamUrl == movie.streamUrl
                        var isFocused by remember { mutableStateOf(false) }
                        
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isFocused = it.isFocused }
                                .focusable()
                                .border(
                                    width = if (isFocused) 2.dp else 1.dp,
                                    color = if (isFocused) GoldGlow else if (isPlaying) LoopRed else Color.White.copy(alpha = 0.05f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    viewModel.startPlaying(movie.streamUrl, movie.title, isLive = false, userAgent = "")
                                    onClose()
                                },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isPlaying) LoopRed.copy(alpha = 0.15f) else Color(0xFF1F1F1F)
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = movie.title,
                                        color = if (isPlaying) LoopRedGlow else Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(
                                        text = "${movie.year} • ★ ${movie.rating}",
                                        color = SoftGreyText,
                                        fontSize = 10.sp,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
