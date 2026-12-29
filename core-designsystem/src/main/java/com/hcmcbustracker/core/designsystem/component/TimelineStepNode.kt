package com.hcmcbustracker.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.hcmcbustracker.core.designsystem.theme.TransitDimens

/**
 * Vertical timeline node for chronological transit legs (walk, wait, bus, transfer, egress).
 */
@Composable
fun TimelineStepNode(
    dotColor: Color,
    lineColor: Color,
    isDashedLine: Boolean,
    showTopLine: Boolean,
    showBottomLine: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        Box(
            modifier = Modifier
                .width(32.dp)
                .fillMaxHeight(),
            contentAlignment = Alignment.TopCenter
        ) {
            Canvas(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
            ) {
                val centerX = size.width / 2f
                val nodeCenterY = 14.dp.toPx()
                val effect = if (isDashedLine) {
                    PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                } else {
                    null
                }
                val stroke = if (isDashedLine) 2.5.dp.toPx() else 3.5.dp.toPx()

                if (showTopLine) {
                    drawLine(
                        color = lineColor,
                        start = Offset(centerX, 0f),
                        end = Offset(centerX, nodeCenterY),
                        strokeWidth = stroke,
                        pathEffect = effect
                    )
                }
                if (showBottomLine) {
                    drawLine(
                        color = lineColor,
                        start = Offset(centerX, nodeCenterY),
                        end = Offset(centerX, size.height),
                        strokeWidth = stroke,
                        pathEffect = effect
                    )
                }
            }

            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(dotColor),
                contentAlignment = Alignment.Center
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(TransitDimens.SpacingSm))

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = TransitDimens.SpacingBase)
        ) {
            content()
        }
    }
}
