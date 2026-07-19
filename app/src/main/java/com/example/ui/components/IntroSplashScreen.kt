package com.example.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LoopRed
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.GoldGlow
import kotlinx.coroutines.delay

@Composable
fun IntroSplashScreen(onFinished: () -> Unit) {
    var startAnimation by remember { mutableStateOf(false) }
    
    val alphaAnim = animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0f,
        animationSpec = tween(1500),
        label = "alpha"
    )
    
    val scaleAnim = animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0.8f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessVeryLow
        ),
        label = "scale"
    )

    LaunchedEffect(Unit) {
        startAnimation = true
        delay(3000)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack),
        contentAlignment = Alignment.Center
    ) {
        // Particle Background Effect
        val infiniteTransition = rememberInfiniteTransition(label = "particles")
        val particleAnim by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(4000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "particle_offset"
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            val count = 20
            for (i in 0 until count) {
                val x = (i * size.width / count + particleAnim * 100) % size.width
                val y = (i * 37 % size.height + particleAnim * 50) % size.height
                drawCircle(
                    color = LoopRed.copy(alpha = 0.1f),
                    radius = 2.dp.toPx(),
                    center = androidx.compose.ui.geometry.Offset(x, y)
                )
            }
        }

        // Central Logo & Branding
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .graphicsLayer(
                    alpha = alphaAnim.value,
                    scaleX = scaleAnim.value,
                    scaleY = scaleAnim.value
                )
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(180.dp)
            ) {
                // Outer Glow
                Box(
                    modifier = Modifier
                        .size(140.dp)
                        .scale(1.2f)
                        .alpha(0.3f)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(LoopRed, Color.Transparent)
                            ),
                            CircleShape
                        )
                )
                
                // Logo Text
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Loop",
                        color = LoopRed,
                        fontSize = 70.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.SansSerif,
                        modifier = Modifier.graphicsLayer(shadowElevation = 30f)
                    )
                    Text(
                        text = "LIVE",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 10.sp,
                        modifier = Modifier.offset(y = (-10).dp)
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(30.dp))
            
            Text(
                text = "welcome to Loop Live",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
            
            Spacer(modifier = Modifier.height(10.dp))
            
            Text(
                text = "جاري التحميل...",
                color = GoldGlow.copy(alpha = 0.6f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
