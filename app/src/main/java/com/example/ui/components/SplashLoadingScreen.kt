package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LoopRed
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SoftGreyText
import kotlinx.coroutines.delay

@Composable
fun SplashLoadingScreen(
    isLoading: Boolean,
    isChannelsLoading: Boolean,
    isMoviesLoading: Boolean,
    isSeriesLoading: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val targetProgress = when {
        isLoading -> 0.35f
        isChannelsLoading -> 0.75f
        else -> 1.0f
    }

    val progress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 300, easing = LinearOutSlowInEasing),
        label = "real_loading_progress"
    )

    val statusText = when {
        isLoading -> "جاري استدعاء الأقسام والتهيأة الأمنية الحقيقية..."
        isChannelsLoading -> "جاري جلب القنوات والترددات الحية ومزامنتها..."
        else -> "اكتمل التحميل الحقيقي! جاري فتح الواجهة..."
    }

    LaunchedEffect(progress) {
        if (progress >= 1.0f) {
            delay(100)
            onFinished()
        }
    }

    // Logo pulsing scale
    val infiniteTransition = rememberInfiniteTransition(label = "pulse_splash")
    val logoScale by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logo_scale"
    )

    // Spin circle rotation
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_rotation"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack),
        contentAlignment = Alignment.Center
    ) {
        // High quality faint red ambient background spotlight glow
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(LoopRed.copy(alpha = 0.15f), Color.Transparent),
                        radius = 1200f
                    )
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp)
        ) {
            // Animated Premium Logo Emblem
            Box(
                modifier = Modifier
                    .size(160.dp)
                    .graphicsLayer(scaleX = logoScale, scaleY = logoScale),
                contentAlignment = Alignment.Center
            ) {
                // outer spinning glowing arc
                Canvas(modifier = Modifier.fillMaxSize().graphicsLayer(rotationZ = rotation)) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(LoopRed, Color.Transparent, LoopRed),
                        ),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Inner secure logo container
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Loop",
                        color = LoopRed,
                        fontSize = 48.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.SansSerif,
                        modifier = Modifier.graphicsLayer(shadowElevation = 20f)
                    )
                    Text(
                        text = "LIVE",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 6.sp,
                        modifier = Modifier.offset(y = (-8).dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            // App branding name
            Text(
                text = "LOOP LIVE",
                color = Color.White,
                fontSize = 32.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 2.sp,
                textAlign = TextAlign.Center
            )

            Text(
                text = "welcome to Loop Live",
                color = SoftGreyText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp)
            )

            Spacer(modifier = Modifier.height(48.dp))

            // Percentage center-piece
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(30.dp))
                    .background(Color.White.copy(alpha = 0.04f))
                    .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(30.dp))
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "${(progress * 100).toInt()}%",
                    color = LoopRed,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Professional Horizontal Loading slider track
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.8f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.06f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(LoopRed.copy(alpha = 0.6f), LoopRed)
                            )
                        )
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Status message text
            Text(
                text = statusText,
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Secure Shield indicator
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.alpha(0.5f)
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = SoftGreyText,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "تشفير سحابي آمن",
                    color = SoftGreyText,
                    fontSize = 9.sp
                )
            }
        }
    }
}
