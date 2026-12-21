package ly.mostanadi.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import ly.mostanadi.app.R
import ly.mostanadi.app.ui.theme.MsTheme

@Composable
fun BiometricLockScreen(
    message: String,
    onUnlock: () -> Unit
) {
    val palette = MsTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.ic_mostanadi),
                contentDescription = "شعار مُستندي",
                modifier = Modifier.size(84.dp)
            )
            Text(
                text = "مُستندي مقفل",
                style = MaterialTheme.typography.headlineSmall,
                color = palette.ink,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "تحقق من هويتك لفتح ملفاتك وبياناتك المشفّرة.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.inkSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = onUnlock,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.ink,
                    contentColor = if (palette.isDark) Color(0xFF0D1117) else Color.White
                ),
                modifier = Modifier.height(50.dp)
            ) {
                Icon(Icons.Rounded.Fingerprint, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(8.dp))
                Text("فتح الخزنة", fontWeight = FontWeight.SemiBold)
            }
            if (message.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.dangerSoft
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.danger,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun FastBrandSplash(onFinished: () -> Unit) {
    val palette = MsTheme.colors
    LaunchedEffect(Unit) {
        delay(450)
        onFinished()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(112.dp)
                    .clip(CircleShape)
                    .background(palette.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_mostanadi),
                    contentDescription = "مُستندي",
                    modifier = Modifier.size(86.dp)
                )
            }
            Text(
                text = "مُستندي",
                style = MaterialTheme.typography.headlineSmall,
                color = palette.ink,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
