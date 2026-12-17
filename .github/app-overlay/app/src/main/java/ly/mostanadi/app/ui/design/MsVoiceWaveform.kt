package ly.mostanadi.app.ui.design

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
import androidx.compose.material3.MaterialTheme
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

/**
 * مؤشر موجي بصري للاستماع الصوتي.
 * بصري فقط: لا يلمس RecognizerIntent ولا RECORD_AUDIO ولا أي تسجيل.
 *
 * @param isListening true أثناء الاستماع فتتحرك الأعمدة، وإلا تبقى ثابتة منخفضة.
 * @param description وصف لقارئ الشاشة (مثل «جارٍ الاستماع»)؛ يُمرَّر من موارد النصوص.
 */
@Composable
fun MsVoiceWaveform(
    isListening: Boolean,
    description: String,
    modifier: Modifier = Modifier,
    barCount: Int = 5,
    maxBarHeight: Dp = 32.dp,
    barWidth: Dp = 4.dp,
    color: Color = MsColors.Primary,
    level: Float = 0.5f,
) {
    val transition = rememberInfiniteTransition(label = "ms-voice-waveform")
    val fractions = List(barCount) { index ->
        val animated by transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = 500 + index * 90,
                    easing = FastOutSlowInEasing,
                ),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "ms-bar-$index",
        )
        if (isListening) (0.12f + animated * (0.25f + level.coerceIn(0f, 1f) * 0.63f)) else 0.25f
    }

    Row(
        modifier = modifier.semantics {
            contentDescription = description
            liveRegion = LiveRegionMode.Polite
        },
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        fractions.forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(barWidth)
                    .height(maxBarHeight * fraction)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(color),
            )
        }
    }
}
