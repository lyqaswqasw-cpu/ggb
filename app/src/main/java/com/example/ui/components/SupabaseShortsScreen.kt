package com.example.ui.components

import android.net.Uri
import android.util.Log
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.data.SupabaseShort
import com.example.data.SupabaseShortsService
import com.example.ui.MainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
@Composable
fun SupabaseShortsScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    
    var shortsList by remember { mutableStateOf<List<SupabaseShort>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isSupabaseOnline by remember { mutableStateOf(false) }

    // Fetch shorts on launch
    LaunchedEffect(Unit) {
        try {
            isLoading = true
            val fetched = SupabaseShortsService.fetchShorts()
            shortsList = fetched
            isSupabaseOnline = fetched.any { it.isFromSupabase }
            isLoading = false
        } catch (e: Exception) {
            errorMessage = "فشل تحميل الفيديوهات القصيرة"
            isLoading = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("supabase_shorts_screen")
    ) {
        if (isLoading) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = Color(0xFFE50914))
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "جاري الاتصال بـ Supabase وتحميل القصص...",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        } else if (errorMessage != null || shortsList.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.CloudOff,
                    contentDescription = null,
                    tint = Color.Gray,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = errorMessage ?: "لا تتوفر فيديوهات قصيرة حالياً",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = {
                        coroutineScope.launch {
                            isLoading = true
                            errorMessage = null
                            val fetched = SupabaseShortsService.fetchShorts()
                            shortsList = fetched
                            isSupabaseOnline = fetched.any { it.isFromSupabase }
                            isLoading = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE50914))
                ) {
                    Text("إعادة المحاولة", color = Color.White)
                }
            }
        } else {
            val pagerState = rememberPagerState(pageCount = { shortsList.size })

            VerticalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1
            ) { page ->
                val short = shortsList[page]
                val isPageActive = pagerState.currentPage == page

                ShortVideoPage(
                    short = short,
                    isActive = isPageActive,
                    isSupabaseOnline = isSupabaseOnline,
                    onToggleLike = { liked ->
                        shortsList = shortsList.mapIndexed { idx, item ->
                            if (idx == page) {
                                item.copy(
                                    isLiked = liked,
                                    likesCount = item.likesCount + (if (liked) 1 else -1)
                                )
                            } else item
                        }
                        coroutineScope.launch {
                            SupabaseShortsService.toggleLike(short.id, liked)
                        }
                    }
                )
            }

            // High-end absolute connection indicator at the top
            Row(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(top = 16.dp, start = 16.dp, end = 16.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Supabase Active Indicator
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .border(
                            width = 1.dp,
                            color = if (isSupabaseOnline) Color(0xFF3ECF8E) else Color(0xFFFF9F0A),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Pulse dot animation
                        val infiniteTransition = rememberInfiniteTransition(label = "pulse")
                        val dotAlpha by infiniteTransition.animateFloat(
                            initialValue = 0.3f,
                            targetValue = 1.0f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1000, easing = LinearEasing),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "dotAlpha"
                        )
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    (if (isSupabaseOnline) Color(0xFF3ECF8E) else Color(0xFFFF9F0A)).copy(alpha = dotAlpha)
                                )
                        )
                        Text(
                            text = if (isSupabaseOnline) "Supabase متصل" else "بث تجريبي متصل",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Brand head label
                Text(
                    text = "قصير",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun ShortVideoPage(
    short: SupabaseShort,
    isActive: Boolean,
    isSupabaseOnline: Boolean,
    onToggleLike: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    
    var isPlayerReady by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(true) }
    var showCommentsSheet by remember { mutableStateOf(false) }

    // Comment state management
    var commentText by remember { mutableStateOf("") }
    var commentsList by remember { mutableStateOf<List<com.example.data.SupabaseComment>>(emptyList()) }
    var isCommentsLoading by remember { mutableStateOf(false) }

    // Fetch comments directly from Supabase live database
    LaunchedEffect(short.id) {
        isCommentsLoading = true
        commentsList = com.example.data.SupabaseShortsService.fetchComments(short.id)
        isCommentsLoading = false
    }

    // Single ExoPlayer instance managed strictly by page lifecycle
    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = true
        }
    }

    // Handle play / pause based on page activation state
    LaunchedEffect(isActive, isPlaying) {
        if (isActive && isPlaying) {
            exoPlayer.play()
        } else {
            exoPlayer.pause()
        }
    }

    // Set and prepare stream URL
    LaunchedEffect(short.videoUrl) {
        isPlayerReady = false
        isBuffering = true
        val mediaItem = MediaItem.fromUri(Uri.parse(short.videoUrl))
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
    }

    // Attach listener
    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    isPlayerReady = true
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Fullscreen ExoPlayer instance
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    player = exoPlayer
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { isPlaying = !isPlaying }
                    )
                }
        )

        // Dark gradient shadow overlays at top and bottom to ensure text and icon legibility
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)
                    )
                )
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                    )
                )
        )

        // Paused big indicator overlay icon
        if (!isPlaying) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f))
                    .align(Alignment.Center)
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier
                        .size(48.dp)
                        .align(Alignment.Center)
                )
            }
        }

        // Buffer indicator overlay
        if (isBuffering) {
            CircularProgressIndicator(
                color = Color(0xFFE50914),
                strokeWidth = 3.dp,
                modifier = Modifier
                    .size(48.dp)
                    .align(Alignment.Center)
            )
        }

        // --- Bottom Left Overlay (Interaction Sidebar Controls) ---
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // User Avatar with follow plus button
            Box(
                modifier = Modifier.size(54.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                AsyncImage(
                    model = short.avatar.ifEmpty { "https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?auto=format&fit=crop&w=150&q=80" },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, Color.White, CircleShape)
                )
                
                // Red plus follow badge
                Box(
                    modifier = Modifier
                        .offset(y = 4.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE50914))
                        .border(1.dp, Color.White, CircleShape)
                        .clickable { /* Follow action */ },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Like / Heart Button
            InteractionButton(
                icon = if (short.isLiked) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                label = short.likesCount.toString(),
                tint = if (short.isLiked) Color(0xFFE50914) else Color.White,
                onClick = { onToggleLike(!short.isLiked) }
            )

            // Comment Button
            InteractionButton(
                icon = Icons.Outlined.ChatBubbleOutline,
                label = (short.commentsCount + commentsList.size - 3).coerceAtLeast(0).toString(),
                onClick = { showCommentsSheet = true }
            )

            // Share Button
            InteractionButton(
                icon = Icons.Outlined.Share,
                label = short.shareCount.toString(),
                onClick = { /* Share dialog */ }
            )

            // Music vinyl disk rotating animation
            val infiniteTransition = rememberInfiniteTransition(label = "musicDisk")
            val angle by infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(4000, easing = LinearEasing)
                ),
                label = "angle"
            )

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .rotate(angle)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color.DarkGray, Color.Black)))
                    .border(2.dp, Color.White.copy(alpha = 0.3f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = short.avatar.ifEmpty { "https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?auto=format&fit=crop&w=150&q=80" },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                )
            }
        }

        // --- Bottom Right Overlay (Author info & details) ---
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .fillMaxWidth(0.72f)
                .padding(end = 16.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Author Displayname
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Spacer(modifier = Modifier.weight(1f))
                
                // Verification badge if Supabase data
                if (short.isFromSupabase) {
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = null,
                        tint = Color(0xFF3ECF8E),
                        modifier = Modifier.size(16.dp)
                    )
                }
                
                Text(
                    text = "@${short.username}",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Right
                )
            }

            // Short Video Caption / Description
            Text(
                text = short.description,
                color = Color.White,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Right,
                modifier = Modifier.fillMaxWidth()
            )

            // Hashtags Row
            if (short.hashtags.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = short.hashtags.joinToString(" ") { "#$it" },
                        color = Color(0xFFFF9F0A),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Right
                    )
                }
            }

            // Audio track rolling marquee indicator
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.4f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "الصوت الأصلي - @${short.username}",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Right
                )
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        // --- Comments Bottom Sheet Overlay ---
        if (showCommentsSheet) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f))
                    .clickable { showCommentsSheet = false }
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF161618)),
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.6f)
                        .align(Alignment.BottomCenter)
                        .clickable(enabled = false) {} // Disable clicks bypassing
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                    ) {
                        // Header handle bar
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(40.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(Color.Gray.copy(alpha = 0.5f))
                            )
                        }

                        // Title with comments count
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { showCommentsSheet = false }) {
                                Icon(Icons.Default.Close, contentDescription = null, tint = Color.White)
                            }
                            Text(
                                text = "التعليقات (${commentsList.size})",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }

                        Divider(color = Color.White.copy(alpha = 0.1f), modifier = Modifier.padding(top = 8.dp))

                        // Comments scrollable list
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            if (isCommentsLoading) {
                                item {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(color = Color(0xFFE50914), modifier = Modifier.size(24.dp))
                                    }
                                }
                            } else if (commentsList.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "لا توجد تعليقات بعد. كن أول من يعلق!",
                                            color = Color.Gray,
                                            fontSize = 13.sp,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            } else {
                                items(commentsList) { comment ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        // Commenter info
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            horizontalAlignment = Alignment.End
                                        ) {
                                            Text(
                                                text = comment.name,
                                                color = Color.White.copy(alpha = 0.9f),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = comment.comment,
                                                color = Color.White.copy(alpha = 0.7f),
                                                fontSize = 12.sp,
                                                textAlign = TextAlign.Right
                                            )
                                        }

                                        // Real/Placeholder Avatar
                                        AsyncImage(
                                            model = comment.avatar.ifEmpty { "https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?auto=format&fit=crop&w=150&q=80" },
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .border(1.dp, Color.White.copy(alpha = 0.1f), CircleShape)
                                        )
                                    }
                                }
                            }
                        }

                        Divider(color = Color.White.copy(alpha = 0.1f))

                        // Write comment text field row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Send button
                            IconButton(
                                onClick = {
                                    if (commentText.isNotEmpty()) {
                                        val newComment = com.example.data.SupabaseComment(
                                            username = "أنت",
                                            name = "أنت",
                                            comment = commentText,
                                            avatar = ""
                                        )
                                        commentsList = listOf(newComment) + commentsList
                                        coroutineScope.launch {
                                            SupabaseShortsService.addComment(short.id, commentText, "me")
                                        }
                                        commentText = ""
                                    }
                                },
                                enabled = commentText.isNotEmpty(),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (commentText.isNotEmpty()) Color(0xFFE50914) else Color.DarkGray)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Send,
                                    contentDescription = null,
                                    tint = Color.White
                                )
                            }

                            // Input field
                            TextField(
                                value = commentText,
                                onValueChange = { commentText = it },
                                placeholder = { Text("أضف تعليقاً عاماً...", color = Color.Gray, fontSize = 13.sp) },
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color(0xFF242426),
                                    unfocusedContainerColor = Color(0xFF242426),
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent
                                ),
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InteractionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(45.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
