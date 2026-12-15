package ly.mostanadi.app.ui.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.shape.RoundedCornerShape

/**
 * مكوّنات واجهة قابلة لإعادة الاستعمال بالهوية المعتمدة.
 * كلها اختيارية: لا يستدعيها أي كود قائم حتى تربطها يدوياً بشاشة محددة.
 */

/** بطاقة بيضاء بزوايا دائرية وظل خفيف. إن مُرّر onClick تصبح قابلة للنقر بحجم لمس كافٍ. */
@Composable
fun MsCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = MsSpacing.Lg,
    content: @Composable ColumnScope.() -> Unit,
) {
    val base = if (onClick != null) {
        modifier
            .heightIn(min = MsDimens.MinTouch)
            .clickable(role = Role.Button, onClick = onClick)
    } else {
        modifier
    }
    Card(
        modifier = base,
        shape = RoundedCornerShape(MsDimens.CardRadius),
        colors = CardDefaults.cardColors(containerColor = MsColors.Surface),
        elevation = CardDefaults.cardElevation(defaultElevation = MsDimens.CardElevation),
        border = BorderStroke(MsDimens.CardBorderWidth, MsColors.Border),
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(MsSpacing.Sm),
            content = content,
        )
    }
}

/** بطاقة إحصائية (رقم + تسمية) يقرأها TalkBack كجملة واحدة. */
@Composable
fun MsStatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    MsCard(modifier = modifier.semantics(mergeDescendants = true) {}) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            color = MsColors.Primary,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MsColors.TextSecondary,
        )
    }
}

/** عنوان قسم موحّد (مثل «أحدث الوثائق»). */
@Composable
fun MsSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MsColors.TextPrimary,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = MsSpacing.Sm),
    )
}

/** حالة فراغ: لا بيانات بعد. الأيقونة والزر اختياريان. */
@Composable
fun MsEmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(MsSpacing.Xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MsSpacing.Sm),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MsColors.TextSecondary,
                modifier = Modifier.size(40.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MsColors.TextPrimary,
            textAlign = TextAlign.Center,
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MsColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Button(
                onClick = onAction,
                modifier = Modifier.heightIn(min = MsDimens.MinTouch),
                colors = ButtonDefaults.buttonColors(containerColor = MsColors.Primary),
            ) { Text(actionLabel) }
        }
    }
}

/** حالة تحميل مع رسالة تُعلن لقارئ الشاشة. */
@Composable
fun MsLoadingState(
    message: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(MsSpacing.Xl)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MsSpacing.Md),
    ) {
        CircularProgressIndicator(color = MsColors.LogoGold)
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MsColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

/** حالة خطأ قابلة لإعادة المحاولة. لا تعرض أي بيانات شخصية. */
@Composable
fun MsErrorState(
    message: String,
    retryLabel: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(MsSpacing.Xl)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MsSpacing.Md),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MsColors.Error,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = onRetry,
            modifier = Modifier.heightIn(min = MsDimens.MinTouch),
            colors = ButtonDefaults.buttonColors(containerColor = MsColors.Primary),
        ) { Text(retryLabel) }
    }
}
