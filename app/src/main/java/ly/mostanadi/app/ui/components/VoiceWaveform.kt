package ly.mostanadi.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ly.mostanadi.app.ui.theme.MsTheme
import kotlin.math.abs

@Composable
fun VoiceWaveform(
    isListening: Boolean,
    description: String,
    modifier: Modifier = Modifier,
    barCount: Int = 11,
    maxBarHeight: Dp = 26.dp,
    barWidth: Dp = 3.dp,
    color: Color = MsTheme.colors.accent
) {
    val transition = rememberInfiniteTransition(label = "voice-waveform")
    val center = (barCount - 1) / 2f

    Row(
        modifier = modifier.semantics {
            contentDescription = description
            liveRegion = LiveRegionMode.Polite
        },
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(barCount) { index ->
            val distance = abs(index - center) / center.coerceAtLeast(1f)
            val envelope = (1f - distance * 0.55f).coerceIn(0.3f, 1f)
            val animated by transition.animateFloat(
                initialValue = 0.22f,
                targetValue = envelope,
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = 360 + (index % 5) * 95,
                        easing = FastOutSlowInEasing
                    ),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "wave-bar-$index"
            )
            val heightFraction = if (isListening) animated else 0.18f * envelope
            Box(
                modifier = Modifier
                    .width(barWidth)
                    .height(maxBarHeight * heightFraction)
                    .clip(CircleShape)
                    .background(if (isListening) color else color.copy(alpha = 0.45f))
            )
        }
    }
}
