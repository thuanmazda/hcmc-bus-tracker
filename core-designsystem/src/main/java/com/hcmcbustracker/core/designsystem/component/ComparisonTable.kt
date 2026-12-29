package com.hcmcbustracker.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hcmcbustracker.core.designsystem.theme.TransitDimens

/**
 * One comparable row rendered by [ComparisonTable].
 *
 * The caller decides the provenance tone; this component only renders it. That keeps the
 * honesty decision (is this number published or did we compute it?) next to the code that
 * actually knows the answer.
 */
data class ComparisonRow(
    val label: String,
    val valueA: String,
    val valueB: String,
    val confidence: ConfidenceChipTone,
    val delta: String? = null
)

/**
 * Side-by-side comparison table for two bus routes.
 *
 * Deliberately plain: a three-column grid with provenance chips on every row, because the
 * promise of the feature is that a rider can trust each number and see where it came from.
 * Rows whose value is absent render "Not published" from the engine, never a placeholder.
 */
@Composable
fun ComparisonTable(
    headerA: String,
    headerB: String,
    rows: List<ComparisonRow>,
    modifier: Modifier = Modifier,
    accentA: Color? = null,
    accentB: Color? = null
) {
    val colorA = accentA ?: MaterialTheme.colorScheme.primary
    val colorB = accentB ?: MaterialTheme.colorScheme.secondary

    Column(modifier = modifier.fillMaxWidth()) {
        // Header: the two route identities, colour-keyed to the map overlays.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = TransitDimens.SpacingSm),
            verticalAlignment = Alignment.Bottom
        ) {
            Spacer(modifier = Modifier.width(110.dp))
            Text(
                text = headerA,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = colorA,
                textAlign = TextAlign.Center
            )
            Text(
                text = headerB,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = colorB,
                textAlign = TextAlign.Center
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        rows.forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = TransitDimens.SpacingSm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.width(110.dp)) {
                    Text(
                        text = row.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    ConfidenceChip(label = row.confidence.label(), tone = row.confidence)
                }
                Text(
                    text = row.valueA,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = row.valueB,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
    }
}

/**
 * Legend explaining the three marker kinds the dual-route map draws.
 *
 * Without this the map is ambiguous: a rider cannot tell whether a grey dot is shared, and
 * the whole point of the feature is knowing which stops both routes serve.
 */
@Composable
fun SharedUniqueLegend(
    labelShared: String,
    labelUniqueA: String,
    labelUniqueB: String,
    routeNoA: String,
    routeNoB: String,
    modifier: Modifier = Modifier,
    colorA: Color? = null,
    colorB: Color? = null,
    colorShared: Color? = null
) {
    val a = colorA ?: MaterialTheme.colorScheme.primary
    val b = colorB ?: MaterialTheme.colorScheme.secondary
    val shared = colorShared ?: MaterialTheme.colorScheme.onSurface

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingBase),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LegendEntry(color = shared, label = labelShared, shape = LegendShape.Shared)
        LegendEntry(color = a, label = "$labelUniqueA $routeNoA", shape = LegendShape.Unique)
        LegendEntry(color = b, label = "$labelUniqueB $routeNoB", shape = LegendShape.Unique)
    }
}

private enum class LegendShape { Shared, Unique }

@Composable
private fun LegendEntry(color: Color, label: String, shape: LegendShape) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
