package com.collective.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.collective.app.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The logo, cut in two along the clasp: the arm reaching down from the top
 * right and the hand reaching up from the bottom left. [progress] 0 = both
 * still outside the tile, 1 = they've met and the picture is exactly the
 * Collective logo.
 */
@Composable
fun ClaspingHands(progress: Float, modifier: Modifier = Modifier, size: Dp = 160.dp) {
    val logo = ImageBitmap.imageResource(R.drawable.collective_logo)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(Color.White),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // How far each half still has to travel, along the diagonal it reaches in on.
            val travel = this.size.width * 0.75f * (1f - progress)
            translate(left = travel, top = -travel) { drawHalf(logo, upperRight = true) }
            translate(left = -travel, top = travel) { drawHalf(logo, upperRight = false) }
        }
    }
}

/**
 * Draws one half of the logo. The cut runs from the top left to the bottom
 * right through the clasp (in the 512px artwork: (0, 90) to (422, 512)), at
 * right angles to the way the two hands move, so they meet edge to edge.
 */
private fun DrawScope.drawHalf(logo: ImageBitmap, upperRight: Boolean) {
    val unit = size.width / 512f
    val cut = Path().apply {
        if (upperRight) {
            moveTo(0f, 0f)
            lineTo(512 * unit, 0f)
            lineTo(512 * unit, 512 * unit)
            lineTo(422 * unit, 512 * unit)
            lineTo(0f, 90 * unit)
        } else {
            moveTo(0f, 90 * unit)
            lineTo(422 * unit, 512 * unit)
            lineTo(0f, 512 * unit)
        }
        close()
    }
    clipPath(cut) {
        drawImage(
            image = logo,
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        )
    }
}

/**
 * Launch screen: the two hands reach in and clasp into the Collective logo,
 * the tile gives a small squeeze, then the name and tagline fade in. About
 * two seconds, once per app start.
 */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val hands = remember { Animatable(0f) }
    val squeeze = remember { Animatable(1f) }
    val words = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        hands.animateTo(1f, tween(durationMillis = 950, easing = FastOutSlowInEasing))
        launch { words.animateTo(1f, tween(durationMillis = 450)) }
        squeeze.animateTo(1.08f, tween(durationMillis = 140))
        squeeze.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
        delay(550)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ClaspingHands(progress = hands.value, modifier = Modifier.scale(squeeze.value))
            Spacer(modifier = Modifier.height(28.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                modifier = Modifier.alpha(words.value),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.login_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.alpha(words.value),
            )
        }
    }
}
