package com.hcmcbustracker.feature.compare

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hcmcbustracker.core.designsystem.component.BusSearchBar
import com.hcmcbustracker.core.designsystem.component.EmptyState
import com.hcmcbustracker.core.designsystem.component.SectionHeader
import com.hcmcbustracker.core.designsystem.component.TransitFilterChip
import com.hcmcbustracker.core.designsystem.component.TransitGhostButton
import com.hcmcbustracker.core.designsystem.theme.CardShape
import com.hcmcbustracker.core.designsystem.theme.TransitDimens
import com.hcmcbustracker.core.designsystem.theme.compareSideA
import com.hcmcbustracker.core.designsystem.theme.compareSideB
import com.hcmcbustracker.core.model.Route
import com.hcmcbustracker.core.model.RouteVariant

/**
 * Route chooser for one side of the comparison.
 *
 * Two-stage on purpose. Stage one lists routes sorted **numerically** by route number, because a
 * rider looking for route 4 should not have to scroll past 140, 18 and 19 to find it. Stage two
 * offers that route's directions, so the comparison can distinguish "route 4 outbound" from
 * "route 4 inbound" — a distinction the overlay genuinely draws differently.
 *
 * Directions are labelled from [RouteVariant.isOutbound] and [RouteVariant.shortName], both
 * dataset facts. Nothing here invents a direction name.
 *
 * Selection state comes from the caller ([selectedVarId]) rather than being re-derived here, so
 * there is exactly one source of truth for which variant is active.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompareRoutePickerSheet(
    side: CompareSide,
    routes: List<Route>,
    query: String,
    onQueryChange: (String) -> Unit,
    variants: List<RouteVariant>,
    currentRouteId: Int?,
    selectedVarId: Int,
    onRouteSelected: (Route) -> Unit,
    onVariantSelected: (RouteVariant) -> Unit,
    onChangeRoute: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sideColor = when (side) {
        CompareSide.A -> MaterialTheme.colorScheme.compareSideA
        CompareSide.B -> MaterialTheme.colorScheme.compareSideB
    }
    val currentRoute = routes.firstOrNull { it.id == currentRouteId }
    val showingVariants = currentRoute != null && variants.isNotEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = TransitDimens.ScreenHorizontalPadding)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(sideColor)
                )
                Text(
                    text = when (side) {
                        CompareSide.A -> "Chọn tuyến A"
                        CompareSide.B -> "Chọn tuyến B"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(TransitDimens.SpacingMd))

            if (!showingVariants) {
                BusSearchBar(
                    query = query,
                    onQueryChange = onQueryChange,
                    placeholder = "Tìm theo số tuyến hoặc tên tuyến"
                )

                Spacer(modifier = Modifier.height(TransitDimens.SpacingSm))

                if (routes.isEmpty()) {
                    EmptyState(
                        title = "Không có tuyến phù hợp",
                        message = "Thử một số tuyến hoặc tên tuyến khác."
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                        items(routes, key = { it.id }) { route ->
                            RoutePickerRow(
                                route = route,
                                sideColor = sideColor,
                                isSelected = route.id == currentRouteId,
                                onClick = { onRouteSelected(route) }
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader(
                        title = "Tuyến ${currentRoute.routeNo}",
                        subtitle = currentRoute.name,
                        modifier = Modifier.weight(1f)
                    )
                    TransitGhostButton(
                        text = "Đổi tuyến",
                        onClick = onChangeRoute
                    )
                }
                Spacer(modifier = Modifier.height(TransitDimens.SpacingSm))

                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    items(variants, key = { it.id }) { variant ->
                        DirectionRow(
                            variant = variant,
                            sideColor = sideColor,
                            isSelected = variant.id == selectedVarId,
                            onClick = { onVariantSelected(variant) }
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(TransitDimens.SpacingBase))
        }
    }
}

@Composable
private fun RoutePickerRow(
    route: Route,
    sideColor: Color,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = TransitDimens.SpacingSm)
            .heightIn(min = TransitDimens.MinTouchTargetSize),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
    ) {
        Box(
            modifier = Modifier
                .clip(CardShape)
                .background(
                    if (isSelected) {
                        sideColor.copy(alpha = 0.15f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    }
                )
                .padding(horizontal = TransitDimens.SpacingSm, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = route.routeNo,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (isSelected) sideColor else MaterialTheme.colorScheme.onSurface
            )
        }

        Text(
            text = route.name,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun DirectionRow(
    variant: RouteVariant,
    sideColor: Color,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val directionLabel = if (variant.isOutbound) "Lượt đi" else "Lượt về"
    val title = variant.shortName.ifBlank { variant.name }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = TransitDimens.SpacingSm)
            .heightIn(min = TransitDimens.MinTouchTargetSize),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingSm)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (isSelected) sideColor else MaterialTheme.colorScheme.outlineVariant)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$directionLabel · ${variant.startStop} → ${variant.endStop}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Chip row offering each direction for a route that already has one chosen. */
@Composable
fun DirectionChips(
    variants: List<RouteVariant>,
    selectedVarId: Int,
    sideColor: Color,
    onVariantSelected: (RouteVariant) -> Unit,
    modifier: Modifier = Modifier
) {
    if (variants.isEmpty()) return

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(TransitDimens.SpacingXs)
    ) {
        variants.forEach { variant ->
            TransitFilterChip(
                text = if (variant.isOutbound) "Lượt đi" else "Lượt về",
                selected = variant.id == selectedVarId,
                onClick = { onVariantSelected(variant) }
            )
        }
    }
}
