package com.hcmcbustracker.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hcmcbustracker.core.designsystem.theme.ConfidenceApprox
import com.hcmcbustracker.core.designsystem.theme.ConfidenceInsufficient
import com.hcmcbustracker.core.designsystem.theme.ConfidenceLive
import com.hcmcbustracker.core.designsystem.theme.ConfidenceSchedule
import com.hcmcbustracker.core.designsystem.theme.PillShape
import com.hcmcbustracker.core.designsystem.theme.TransitDimens

enum class ConfidenceBadgeLevel {
    LIVE,
    SCHEDULE,
    APPROXIMATE,
    INSUFFICIENT
}

/**
 * Reusable pill displaying ETA provenance & confidence using semantic Modern Transit tokens.
 */
@Composable
fun ConfidenceBadge(
    label: String,
    level: ConfidenceBadgeLevel,
    modifier: Modifier = Modifier
) {
    val accentColor: Color = when (level) {
        ConfidenceBadgeLevel.LIVE -> ConfidenceLive
        ConfidenceBadgeLevel.SCHEDULE -> ConfidenceSchedule
        ConfidenceBadgeLevel.APPROXIMATE -> ConfidenceApprox
        ConfidenceBadgeLevel.INSUFFICIENT -> ConfidenceInsufficient
    }

    Surface(
        modifier = modifier,
        shape = PillShape,
        color = accentColor.copy(alpha = 0.13f)
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = TransitDimens.SpacingSm,
                vertical = TransitDimens.SpacingXs
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Spacer(modifier = Modifier.width(TransitDimens.SpacingXs))
            Text(
                text = label,
                color = accentColor,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1
            )
        }
    }
}
