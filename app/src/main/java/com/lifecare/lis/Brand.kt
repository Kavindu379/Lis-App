package com.lifecare.lis

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PortalLogo(size: Dp, modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.portal_logo), contentDescription = "Life Care logo", modifier = modifier.size(size))
}

@Composable
fun OpeningIntro(onFinished: () -> Unit) {
    val opacity = remember { Animatable(0f) }
    val scale = remember { Animatable(0.94f) }
    val textOpacity = remember { Animatable(0f) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { opacity.animateTo(1f, animationSpec = tween(550, easing = FastOutSlowInEasing)) }
        launch { scale.animateTo(1f, animationSpec = tween(850, easing = FastOutSlowInEasing)) }
        launch { delay(200); textOpacity.animateTo(1f, animationSpec = tween(500)) }
        progress.animateTo(1f, animationSpec = tween(1450, easing = FastOutSlowInEasing))
        onFinished()
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFF8FBFF), Color(0xFFEAF2FF)))), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            PortalLogo(120.dp, Modifier.graphicsLayer { alpha = opacity.value; scaleX = scale.value; scaleY = scale.value })
            Spacer(Modifier.height(20.dp))
            Column(Modifier.alpha(textOpacity.value), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("LIFE CARE", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A))
                Spacer(Modifier.height(4.dp))
                Text("Your laboratory, connected.", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF64748B), textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(38.dp))
            Box(Modifier.width(76.dp).height(4.dp).background(Color(0xFFD9E6F8), RoundedCornerShape(50))) {
                Box(Modifier.fillMaxWidth().height(4.dp).graphicsLayer { scaleX = progress.value; transformOrigin = TransformOrigin(0f, 0.5f) }.background(Color(0xFF2563EB), RoundedCornerShape(50)))
            }
        }
    }
}
