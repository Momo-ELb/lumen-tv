package be.lumen.tv.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import be.lumen.tv.model.TileShape
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/**
 * Coins « squircle » (superellipse) : les coins d'un rectangle sont remplacés par des quarts de superellipse
 * de rayon [radiusFraction] × le plus petit côté. Plus doux qu'un arrondi classique.
 */
class SquircleShape(private val radiusFraction: Float = 0.32f, private val exponent: Double = 4.0) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = minOf(size.width, size.height) * radiusFraction
        val path = Path()
        val steps = 12
        // Centres des quatre coins, dans l'ordre : haut droit, bas droit, bas gauche, haut gauche.
        val corners = listOf(
            Triple(size.width - r, r, 0.0),
            Triple(size.width - r, size.height - r, 90.0),
            Triple(r, size.height - r, 180.0),
            Triple(r, r, 270.0),
        )
        var first = true
        for ((cx, cy, start) in corners) {
            for (i in 0..steps) {
                val angle = Math.toRadians(start - 90 + 90.0 * i / steps)
                val c = cos(angle)
                val s = sin(angle)
                val x = cx + r * (abs(c).pow(2 / exponent) * sign(c)).toFloat()
                val y = cy + r * (abs(s).pow(2 / exponent) * sign(s)).toFloat()
                if (first) path.moveTo(x, y) else path.lineTo(x, y)
                first = false
            }
        }
        path.close()
        return Outline.Generic(path)
    }
}

/** Forme d'une tuile d'app selon le réglage de l'utilisateur. */
fun tileShape(shape: TileShape, default: Shape = RoundedCornerShape(8.dp)): Shape = when (shape) {
    TileShape.DEFAULT -> default
    TileShape.ROUNDED -> RoundedCornerShape(8.dp)
    TileShape.CAPSULE -> RoundedCornerShape(percent = 50)
    TileShape.SQUARE -> RoundedCornerShape(0.dp)
    TileShape.SQUIRCLE -> SquircleShape()
}
