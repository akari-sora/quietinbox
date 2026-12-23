package dev.quietinbox.core.designsystem.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A label names the column it stands under, in both directions, and is there to be read. */
@RunWith(AndroidJUnit4::class)
class ChartsTest {
    @get:Rule
    val rule = createComposeRule()

    /** The hours of the day with one message at seven in the evening, 296dp wide as on a 360dp phone. */
    private val evening = List(24) { if (it == 19) 1 else 0 }
    private val hours = listOf(0, 6, 12, 18, 23).associateWith { "$it" }

    private fun show(direction: LayoutDirection, fontScale: Float = 1f) = rule.setContent {
        val density = LocalDensity.current.density
        CompositionLocalProvider(LocalLayoutDirection provides direction, LocalDensity provides Density(density, fontScale)) {
            MaterialTheme {
                Column(Modifier.width(296.dp)) {
                    BarChart(evening, Modifier.testTag("bars"), labels = hours, barColor = Color.Red, trackColor = Color.White)
                    HeatMapChart(
                        values = List(7) { evening },
                        rowLabels = listOf("الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "Th 6", "Th 7", "CN"),
                        description = "",
                        modifier = Modifier.testTag("map"),
                        columnLabels = mapOf(1 to "one", 13 to "thirteen", 20 to "twenty"),
                        lowColor = Color.White,
                        highColor = Color.Red,
                    )
                }
            }
        }
    }

    /** The middle of what is drawn in red inside the chart, in the chart's own pixels. */
    private fun marked(tag: String): Float {
        val pixels = rule.onNodeWithTag(tag).captureToImage().toPixelMap()
        val columns = (0 until pixels.width).filter { x -> (0 until pixels.height).any { y -> pixels[x, y].let { it.red > .9f && it.green < .1f && it.blue < .1f } } }
        return (columns.first() + columns.last()) / 2f
    }

    private fun bounds(text: String): Rect = rule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot

    @Test
    fun theHourUnderABarIsTheHourOfTheBar_leftToRight() {
        show(LayoutDirection.Ltr)
        // 19 is the column after the label 18, and well before 23.
        assertTrue(marked("bars") > bounds("18").left && marked("bars") < bounds("23").right)
        assertTrue(marked("map") > bounds("thirteen").left && marked("map") < bounds("twenty").left)
    }

    @Test
    fun theHourUnderABarIsTheHourOfTheBar_rightToLeft() {
        show(LayoutDirection.Rtl)
        assertTrue("the first hour is at the right", bounds("0").left > bounds("23").right)
        assertTrue(marked("bars") < bounds("18").right && marked("bars") > bounds("23").left)
        assertTrue(marked("map") < bounds("thirteen").right && marked("map") > bounds("twenty").right)
    }

    @Test
    fun noLabelIsCut_alsoWithLargerText() {
        show(LayoutDirection.Rtl, fontScale = 1.3f)
        for (text in hours.values + listOf("twenty", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "Th 6", "Th 7")) {
            val layouts = ArrayList<TextLayoutResult>()
            rule.onNodeWithText(text).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            val layout = layouts.single()
            assertEquals(text, 1, layout.lineCount)
            assertEquals(text, text.length, layout.getLineEnd(0, visibleEnd = true))
            assertTrue("$text has ${layout.size.width} of ${layout.multiParagraph.maxIntrinsicWidth}", layout.size.width >= layout.multiParagraph.maxIntrinsicWidth)
        }
    }
}
