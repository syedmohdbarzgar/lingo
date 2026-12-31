package org.token.english.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.token.english.core.designsystem.AppSpacing
import org.token.english.core.designsystem.LocalAppExtendedColors
import org.token.english.core.designsystem.PillShape

/**
 * The ad-free offer, made hard to miss on purpose.
 *
 * A plain white card among white Home cards read as one more lesson panel, so a
 * learner who wanted the ads gone could scroll past the route without noticing it
 * (design review of the companion offer). This card uses the full-strength brand
 * fill and white ink — the same high-contrast pair the free-access status card
 * uses — with a crossed-out-ads icon, a short benefit list and one clear action.
 *
 * It catches attention with contrast, hierarchy and a concrete benefit, never
 * with fake urgency, a countdown or a guilt line: ads stay a fair trade for a
 * free app, and the copy says the route is free and keeps every lesson open.
 *
 * All colours come from the theme (`brandStrong` / `onBrandStrong` and translucent
 * ink), so the card holds contrast in both light and dark themes.
 */
@Composable
fun AdFreeOfferCard(
    title: String,
    body: String,
    actionText: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String = "رایگان و همیشگی",
    benefits: List<String> = listOf("بدون اشتراک و پرداخت", "همهٔ درس‌ها باز می‌مانند"),
) {
    val extended = LocalAppExtendedColors.current
    val ink: Color = extended.onBrandStrong
    val softInk = ink.copy(alpha = 0.16f)
    AppCard(
        modifier = modifier,
        containerColor = extended.brandStrong,
        contentColor = ink,
        borderColor = extended.brandStrong,
        borderWidth = 0.dp,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.compact),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(softInk),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Block,
                        contentDescription = null,
                        tint = ink,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        color = ink,
                        modifier = Modifier
                            .clip(PillShape)
                            .background(softInk)
                            .padding(horizontal = AppSpacing.compact, vertical = 4.dp),
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = ink,
                    )
                }
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = ink,
            )
            if (benefits.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                    benefits.forEach { benefit ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = ink,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = benefit,
                                style = MaterialTheme.typography.labelLarge,
                                color = ink,
                            )
                        }
                    }
                }
            }
            PrimaryButton(
                text = actionText,
                onClick = onAction,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = AppSpacing.xs),
                containerColor = ink,
                contentColor = extended.brandStrong,
            )
        }
    }
}
