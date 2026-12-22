package io.github.bellsync.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object BellSyncDimens {
    val ScreenHorizontalPadding = 20.dp
    val SectionSpacing = 22.dp
    val ItemSpacing = 12.dp
    val SmallSpacing = 8.dp
    val TinySpacing = 4.dp
    val ButtonHeight = 50.dp
    val CardCornerRadius = 18.dp
    val ChipCornerRadius = 50.dp
}

val BellSyncShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(BellSyncDimens.CardCornerRadius),
    large = RoundedCornerShape(24.dp)
)
