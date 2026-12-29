package com.hcmcbustracker.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes

/**
 * Standard Material 3 Shape hierarchy for the 1.2.0 identity.
 *
 * Radii are wider than the Material default so that cards, sheets and chips read
 * as one calm family. Every value comes from [TransitDimens] so the ramp can be
 * tuned in one place.
 */
val HcmcShapes = Shapes(
    extraSmall = RoundedCornerShape(TransitDimens.RadiusXs),
    small = RoundedCornerShape(TransitDimens.RadiusSm),
    medium = RoundedCornerShape(TransitDimens.RadiusMd),
    large = RoundedCornerShape(TransitDimens.RadiusCard),
    extraLarge = RoundedCornerShape(TransitDimens.RadiusSheet)
)

val PillShape = RoundedCornerShape(TransitDimens.RadiusPill)
val CardShape = RoundedCornerShape(TransitDimens.RadiusCard)
val SmallCardShape = RoundedCornerShape(TransitDimens.RadiusMd)
val BottomSheetShape = RoundedCornerShape(
    topStart = TransitDimens.RadiusSheet,
    topEnd = TransitDimens.RadiusSheet,
    bottomStart = TransitDimens.RadiusNone,
    bottomEnd = TransitDimens.RadiusNone
)
val BadgeShape = RoundedCornerShape(TransitDimens.RadiusSm)
