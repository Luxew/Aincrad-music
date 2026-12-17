package com.stash.core.ui.nervegear

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * The NerveGear menu's glyphs: Aincrad Music's own, drawn here from circles, curves and polygons on a 24-unit grid
 * (DESIGN.md: own, simple icons). The reference sheet sets the language (a person, two people, a bag, a map, a gear,
 * white on a circle); nothing is traced from it. Solid silhouettes, one colour: the menu tints them and draws the
 * circle and rings around them ([NerveGearMenuButton]).
 */
object NerveGearIcons {

    /** Status: a person, head and shoulders. */
    val Status: ImageVector by lazy {
        glyph("Status") {
            solid { circle(12f, 7.5f, 4f) }
            solid {
                moveTo(4f, 21f)
                curveTo(4f, 16.2f, 7.6f, 13.5f, 12f, 13.5f)
                curveTo(16.4f, 13.5f, 20f, 16.2f, 20f, 21f)
                close()
            }
        }
    }

    /** Inventory: a bag, its handle an arch over a body that widens to the base, with a clasp let into it. */
    val Inventory: ImageVector by lazy {
        glyph("Inventory") {
            // Handle
            solid {
                moveTo(8f, 9f)
                lineTo(8f, 6f)
                curveTo(8f, 4.3f, 9.3f, 3f, 11f, 3f)
                lineTo(13f, 3f)
                curveTo(14.7f, 3f, 16f, 4.3f, 16f, 6f)
                lineTo(16f, 9f)
                lineTo(14.2f, 9f)
                lineTo(14.2f, 6.2f)
                curveTo(14.2f, 5.4f, 13.6f, 4.8f, 12.8f, 4.8f)
                lineTo(11.2f, 4.8f)
                curveTo(10.4f, 4.8f, 9.8f, 5.4f, 9.8f, 6.2f)
                lineTo(9.8f, 9f)
                close()
            }
            // Body, and the clasp as a window through it.
            solid(PathFillType.EvenOdd) {
                moveTo(5f, 9.8f)
                lineTo(19f, 9.8f)
                lineTo(20.5f, 19f)
                curveTo(20.7f, 20.1f, 19.9f, 21f, 18.8f, 21f)
                lineTo(5.2f, 21f)
                curveTo(4.1f, 21f, 3.3f, 20.1f, 3.5f, 19f)
                close()
                moveTo(10.6f, 12.2f)
                lineTo(13.4f, 12.2f)
                lineTo(13.4f, 14.8f)
                lineTo(10.6f, 14.8f)
                close()
            }
        }
    }

    /** Explore: a map folded in three, a spot marked on its middle panel. */
    val Explore: ImageVector by lazy {
        glyph("Explore") {
            // The panels zigzag: the top edge runs 6, 4, 6, 4 across x = 3, 9, 15, 21, the bottom 20, 18, 20, 18,
            // with a narrow gap at each fold.
            solid {
                moveTo(3f, 6f)
                lineTo(8.6f, 4.13f)
                lineTo(8.6f, 18.13f)
                lineTo(3f, 20f)
                close()
            }
            solid(PathFillType.EvenOdd) {
                moveTo(9.4f, 4.13f)
                lineTo(14.6f, 5.87f)
                lineTo(14.6f, 19.87f)
                lineTo(9.4f, 18.13f)
                close()
                circle(12f, 10.5f, 1.6f)
            }
            solid {
                moveTo(15.4f, 5.87f)
                lineTo(21f, 4f)
                lineTo(21f, 18f)
                lineTo(15.4f, 19.87f)
                close()
            }
        }
    }

    /** Skills: three faders of an equalizer. */
    val Skills: ImageVector by lazy {
        glyph("Skills") {
            for (x in floatArrayOf(5.25f, 11.25f, 17.25f)) {
                solid {
                    moveTo(x, 3f)
                    lineTo(x + 1.5f, 3f)
                    lineTo(x + 1.5f, 21f)
                    lineTo(x, 21f)
                    close()
                }
            }
            solid { circle(6f, 15f, 2.6f) }
            solid { circle(12f, 8f, 2.6f) }
            solid { circle(18f, 13f, 2.6f) }
        }
    }

    /** Party: two people, one a step behind the other. */
    val Party: ImageVector by lazy {
        glyph("Party") {
            solid { circle(16.5f, 7f, 3f) }
            solid {
                moveTo(14.6f, 13.1f)
                curveTo(15.2f, 13f, 15.8f, 13f, 16.5f, 13f)
                curveTo(19.8f, 13f, 22f, 15.2f, 22f, 18.5f)
                lineTo(17.6f, 18.5f)
                curveTo(17.3f, 16.2f, 16.2f, 14.4f, 14.6f, 13.1f)
                close()
            }
            solid { circle(9f, 8f, 3.5f) }
            solid {
                moveTo(2f, 20.5f)
                curveTo(2f, 16.4f, 5.1f, 14f, 9f, 14f)
                curveTo(12.9f, 14f, 16f, 16.4f, 16f, 20.5f)
                close()
            }
        }
    }

    /** System: a gear of eight teeth with its hub open. */
    val System: ImageVector by lazy {
        glyph("System") {
            solid(PathFillType.EvenOdd) {
                val inner = 7.4f
                val outer = 10f
                for (tooth in 0 until 8) {
                    val centre = tooth * 45f
                    val points = listOf(inner to centre - 15f, outer to centre - 9f, outer to centre + 9f, inner to centre + 15f)
                    points.forEachIndexed { i, (r, degrees) ->
                        val rad = Math.toRadians(degrees.toDouble())
                        val x = 12f + r * cos(rad).toFloat()
                        val y = 12f + r * sin(rad).toFloat()
                        if (tooth == 0 && i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                }
                close()
                circle(12f, 12f, 3.2f)
            }
        }
    }
}

/** A 24-unit glyph; its paths are filled black, which the menu's tint replaces. */
private fun glyph(name: String, paths: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = "NerveGear.$name",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(paths).build()

/** One filled path. Shapes that only add go in paths of their own, so their windings never cut each other. */
private fun ImageVector.Builder.solid(fillType: PathFillType = PathFillType.NonZero, shape: PathBuilder.() -> Unit) {
    path(fill = SolidColor(Color.Black), pathFillType = fillType, pathBuilder = shape)
}

/** A whole circle as two half arcs. */
private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
    moveTo(cx - r, cy)
    arcToRelative(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, dx1 = 2 * r, dy1 = 0f)
    arcToRelative(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, dx1 = -2 * r, dy1 = 0f)
    close()
}
