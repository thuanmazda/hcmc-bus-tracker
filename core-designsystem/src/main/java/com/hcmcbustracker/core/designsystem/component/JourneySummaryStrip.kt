package com.hcmcbustracker.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.tabularNumbers
import kotlin.math.roundToInt

data class JourneyRouteChipData(
    val routeNo: String,
    val colorHex: String? = null
)

/**
 * Compact strip summarizing bus route chain (e.g. `01 > 150`), transfer count, and walk distance.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JourneySummaryStrip(
    routes: List<JourneyRouteChipData>,
    transferCount: Int,
    walkDistanceMeters: Double,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs),
        verticalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
    ) {
        routes.forEachIndexed { index, route ->
            if (index > 0) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(TransitDimens.IconSm)
                        .align(Alignment.CenterVertically)
                )
            }
            RouteBadge(
                routeNo = route.routeNo,
                backgroundColor = parseRouteColor(route.colorHex),
                modifier = Modifier.align(Alignment.CenterVertically)
            )
        }

        val transferLabel = if (transferCount <= 0) "Đi thẳng" else "$transferCount đổi tuyến"
        Surface(
            shape = RoundedCornerShape(TransitDimens.RadiusXs),
            color = if (transferCount <= 0) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            modifier = Modifier.align(Alignment.CenterVertically)
        ) {
            Text(
                text = transferLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (transferCount <= 0) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(
                    horizontal = TransitDimens.SpacingSm,
                    vertical = TransitDimens.SpacingXs
                )
            )
        }

        val walkText = if (walkDistanceMeters < 1000.0) {
            "${walkDistanceMeters.roundToInt()} m"
        } else {
            String.format("%.1f km", walkDistanceMeters / 1000.0)
        }
        Surface(
            shape = RoundedCornerShape(TransitDimens.RadiusXs),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.align(Alignment.CenterVertically)
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = TransitDimens.SpacingSm,
                    vertical = TransitDimens.SpacingXs
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
                    contentDescription = "Đi bộ",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(TransitDimens.IconXs)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = walkText,
                    style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
