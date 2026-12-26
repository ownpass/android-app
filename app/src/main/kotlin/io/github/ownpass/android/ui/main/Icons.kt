package io.github.ownpass.android.ui.main

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * The line icons of the mockup, and for the types it does not draw those of the design system. A part that is joined
 * to a circle or a box has to start with a capital "M": a small one counts from where the part before it ended.
 */
private fun line(path: String): ImageVector = ImageVector.Builder("icon", 24.dp, 24.dp, 24f, 24f)
    .addPath(
        PathParser().parsePathString(path).toNodes(),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    )
    .build()

private fun circle(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

private fun box(x: Int, y: Int, w: Int, h: Int) = "M$x ${y}h${w}v${h}h${-w}Z"

object Icons {
    val Back = line("M19 12H5M11 6l-6 6 6 6")
    val Close = line("M6 6l12 12M18 6 6 18")
    val Folder = line("M3 6h6l2 2h10v11H3Z")
    val Lock = line(box(5, 11, 14, 10) + "M8 11V8a4 4 0 0 1 8 0v3")
    val Search = line(circle(11f, 11f, 7f) + "M20 20l-4-4")
    val Chevron = line("m9 6 6 6-6 6")
    val Down = line("m6 9 6 6 6-6")
    val Check = line("m5 12 4.5 4.5L19 7")
    val Plus = line("M12 5v14M5 12h14")
    val Copy = line(box(9, 9, 11, 11) + "M5 15V5a1 1 0 0 1 1-1h10")
    val Eye = line("M2 12s4-7 10-7 10 7 10 7-4 7-10 7-10-7-10-7Z" + circle(12f, 12f, 3f))
    val Open = line("M14 4h6v6M20 4l-9 9M18 13v7H4V6h7")
    val Edit = line("M4 20l1-4L16 5l3 3L8 19Z")
    val More = line("M12 5h.01M12 12h.01M12 19h.01")
    val Share = line(circle(9f, 8f, 3f) + "M3 20a6 6 0 0 1 12 0M18 8v6M15 11h6")
    val Again = line("M20 11a8 8 0 1 0-2 6M20 5v6h-6")
    val Sliders = line("M4 7h10M18 7h2M4 17h2M10 17h10" + circle(16f, 7f, 2.5f) + circle(8f, 17f, 2.5f))
    val Vault = line(box(3, 4, 18, 16) + circle(12f, 12f, 3.5f) + "M12 8.500V7M12 17v-1.500")
    val Dice = line(box(4, 4, 16, 16) + "M9 9h.01M15 15h.01M15 9h.01M9 15h.01M12 12h.01")

    val Fingerprint = line(
        "M6 19c1-2 1.500-4 1.500-7a4.500 4.500 0 0 1 9 0c0 4-.5 6-1.500 9M12 12c0 4-1 7-2.500 9" +
            "M3.500 15c.5-1 .5-2 .5-3a8 8 0 0 1 14-5.300M20 11v2c0 2-.2 3-.5 4.500",
    )

    private val key = line(circle(8f, 14f, 4f) + "M11 11l8-8M16 6l3 3")
    private val types = mapOf(
        "login" to key,
        "mfa" to line(circle(12f, 13f, 8f) + "M12 9v4l3 2M10 2h4"),
        "note" to line("M6 3h9l4 4v14H6ZM9 12h7M9 16h7"),
        "card" to line(box(3, 5, 18, 14) + "M3 10h18"),
        "loyalty" to line("M4 6v12M7 6v12M11 6v12M13 6v12M17 6v12M20 6v12"),
        "wifi" to line("M3 9a14 14 0 0 1 18 0M6.500 13a9 9 0 0 1 11 0M10 17a3.500 3.500 0 0 1 4 0M12 20h.01"),
        "identity" to line(box(3, 5, 18, 14) + circle(9f, 11f, 2f) + "M6 16a3.500 3.500 0 0 1 6 0M15 10h3M15 14h3"),
        "bank" to line("M3 9l9-5 9 5ZM5 12v6M10 12v6M14 12v6M19 12v6M3 21h18"),
        "ssh" to line(box(3, 4, 18, 16) + "M7 9l3 3-3 3M13 15h4"),
        "database" to line(box(4, 4, 16, 7) + box(4, 13, 16, 7) + "M8 7.500h.01M8 16.500h.01"),
        "licence" to line(circle(12f, 9f, 5f) + "M9 13.500 8 21l4-2 4 2-1-7.500"),
        "contact" to line(circle(12f, 8f, 4f) + "M4 21c1-5 15-5 16 0"),
        "recovery" to line("M4 12a8 8 0 0 1 14-5l2-2v6h-6l2-2a5 5 0 1 0 1 5"),
        "api" to line("M8 4c-3 0-3 2-3 4s0 3-2 4c2 1 2 2 2 4s0 4 3 4M16 4c3 0 3 2 3 4s0 3 2 4c-2 1-2 2-2 4s0 4-3 4"),
        "email" to line(box(3, 5, 18, 14) + "M3 7l9 6 9-6"),
        "subscription" to line(box(3, 5, 18, 16) + "M3 10h18M8 3v4M16 3v4"),
        "crypto" to line(circle(12f, 12f, 9f) + "M9 8h4.500a2 2 0 0 1 0 4H9M9 12h5a2 2 0 0 1 0 4H9M9 7v10M12 6v2M12 16v2"),
    )

    /** For a type the server added. */
    private val generic = line(box(4, 4, 16, 16) + "M8 12h8M12 8v8")

    fun type(id: String) = types[id] ?: generic
}
