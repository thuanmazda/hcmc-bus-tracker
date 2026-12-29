package com.hcmcbustracker.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.liveAccent

/**
 * The only sanctioned way to render a genuinely live indicator.
 *
 * Green is reserved exclusively for LIVE / ACTIVE semantics across the whole app (see
 * `docs/PHASE_17_DESIGN_SYSTEM_SPEC.md`). This dot therefore reads its colour from
 * [liveAccent] and must never be reused as decoration.
 *
 * @param active false renders the dot in a neutral outline colour so a "not live" state is
 *   still legible without borrowing the LIVE colour.
 */
@Composable
fun LiveDot(
    modifier: Modifier = Modifier,
    active: Boolean = true,
    size: androidx.compose.ui.unit.Dp = 8.dp,
    contentDescription: String? = null
) {
    val dotColor = if (active) {
        MaterialTheme.colorScheme.liveAccent
    } else {
        MaterialTheme.colorScheme.outline
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(dotColor)
            .semantics {
                this.contentDescription = contentDescription ?: if (active) "Live" else "Not live"
            }
    )
}

/**
 * Small pill that states where a number came from.
 *
 * Deliberately the single source of truth for provenance styling: a measured figure, an
 * operator-declared figure and an unavailable figure must look different, because the app
 * promises never to present an estimate as a measurement.
 */
@Composable
fun ConfidenceChip(
    label: String,
    tone: ConfidenceChipTone,
    modifier: Modifier = Modifier
) {
    val (dotColor, containerAlpha) = when (tone) {
        ConfidenceChipTone.MEASURED -> MaterialTheme.colorScheme.liveAccent to 0.13f
        ConfidenceChipTone.DERIVED -> MaterialTheme.colorScheme.primary to 0.10f
        ConfidenceChipTone.DECLARED -> MaterialTheme.colorScheme.secondary to 0.12f
        ConfidenceChipTone.UNAVAILABLE -> MaterialTheme.colorScheme.outline to 0.10f
    }
    val textColor = when (tone) {
        ConfidenceChipTone.MEASURED -> MaterialTheme.colorScheme.liveAccent
        ConfidenceChipTone.DERIVED -> MaterialTheme.colorScheme.primary
        ConfidenceChipTone.DECLARED -> MaterialTheme.colorScheme.secondary
        ConfidenceChipTone.UNAVAILABLE -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(dotColor.copy(alpha = containerAlpha))
            .padding(horizontal = TransitDimens.SpacingSm, vertical = 3.dp)
            .semantics { contentDescription = "Data source: $label" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            maxLines = 1
        )
    }
}

/** Provenance tones understood by [ConfidenceChip]. */
enum class ConfidenceChipTone {
    /** We computed this from geometry or a real stop sequence. */
    MEASURED,

    /** Arithmetic over dataset fields — still derived, not published. */
    DERIVED,

    /** Operator free text passed through verbatim. */
    DECLARED,

    /** The dataset does not carry this value; shown as absent, never invented. */
    UNAVAILABLE
}

/**
 * A single labelled figure, optionally paired with its provenance.
 *
 * Used by the comparison panel and by any summary surface that needs to state a number and
 * its trust level together.
 */
@Composable
fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    caption: String? = null,
    accentDotColor: androidx.compose.ui.graphics.Color? = null,
    confidence: ConfidenceChipTone? = null
) {
    Column(
        modifier = modifier.padding(vertical = TransitDimens.SpacingXs),
        verticalArrangement = Arrangement.spacedBy(TransitDimens.Spacing2xs)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
        ) {
            if (accentDotColor != null) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accentDotColor)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
        if (caption != null) {
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
        Spacer(modifier = Modifier.height(1.dp))
        if (confidence != null) {
            ConfidenceChip(label = confidence.label(), tone = confidence)
        }
    }
}

/** Human-readable, rider-facing wording for each provenance tone. */
fun ConfidenceChipTone.label(): String = when (this) {
    ConfidenceChipTone.MEASURED -> "Measured"
    ConfidenceChipTone.DERIVED -> "Derived"
    ConfidenceChipTone.DECLARED -> "Operator data"
    ConfidenceChipTone.UNAVAILABLE -> "Not published"
}

/** Section heading with an optional trailing action slot. */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.padding(vertical = TransitDimens.SpacingXs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailing?.invoke()
    }
}
