package com.dawainnovation.lens.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object DawaShapes {
    val pill = CircleShape
    val md = RoundedCornerShape(16.dp)
    val utilityCard = RoundedCornerShape(18.dp)
    val xl = RoundedCornerShape(24.dp)
    val editorialCard = RoundedCornerShape(24.dp)
    val heroCard = RoundedCornerShape(28.dp)
    val sheetTop = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val inputField = RoundedCornerShape(16.dp)
}

val DawaMaterialShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = DawaShapes.utilityCard,
    large = DawaShapes.editorialCard,
    extraLarge = DawaShapes.heroCard,
)
