package com.hcmcbustracker.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hcmcbustracker.core.designsystem.theme.CardShape
import com.hcmcbustracker.core.designsystem.theme.TransitDimens

/**
 * Selector field for one side of the route comparison.
 *
 * Reads as a first-class control rather than a form input: a coloured side marker, the
 * currently selected route, and a disclosure affordance. Colour-keyed to the matching map
 * overlay so the rider can connect "side A" on the panel to "side A" on the map.
 */
@Composable
fun CompareSelectorField(
    sideLabel: String,
    routeTitle: String,
    variantSubtitle: String?,
    sideColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Choose a route",
    enabled: Boolean = true
) {
    val hasSelection = routeTitle.isNotBlank()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = TransitDimens.ButtonHeightDefault)
            .clip(CardShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(
                horizontal = TransitDimens.SpacingMd,
                vertical = TransitDimens.SpacingSm
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(sideColor)
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = sideLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = if (hasSelection) routeTitle else placeholder,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (hasSelection) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (hasSelection) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (hasSelection && !variantSubtitle.isNullOrBlank()) {
                Text(
                    text = variantSubtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Icon(
            imageVector = Icons.Default.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(TransitDimens.IconMd)
        )
    }
}
