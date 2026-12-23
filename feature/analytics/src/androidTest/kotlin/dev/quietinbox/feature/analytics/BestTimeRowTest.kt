package dev.quietinbox.feature.analytics

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.platform.app.InstrumentationRegistry
import dev.quietinbox.core.analytics.BandCount
import dev.quietinbox.core.analytics.BestTimeReport
import dev.quietinbox.core.analytics.ConversationBand
import dev.quietinbox.core.analytics.TimeBand
import dev.quietinbox.core.designsystem.theme.QuietInboxTheme
import dev.quietinbox.platform.storage.repo.ConversationLabel
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.Locale

/** With the longest words and the largest text a row still says which chat it is about. */
class BestTimeRowTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun theNameOfTheChatKeepsItsPlace_spanish_largestText(): Unit {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val spanish = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag("es")) }
        val state = AnalyticsUiState(
            loading = false,
            bestTime = BestTimeReport(
                listOf(ConversationBand(conversationId = 1, band = TimeBand.entries.last { it.startHour == 18 }, bandCount = 9, total = 12, share = .75)),
                listOf(BandCount(TimeBand.entries.first(), 12, 1.0)),
            ),
            labels = mapOf(1L to ConversationLabel(1, "Familia Fernández", "com.example.chat", "k")),
        )
        rule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(
                LocalConfiguration provides spanish,
                LocalContext provides context.createConfigurationContext(spanish),
                LocalDensity provides Density(density, fontScale = 2f),
            ) {
                QuietInboxTheme { Box(Modifier.width(360.dp)) { LazyColumn { bestTimeTab(state) {} } } }
            }
        }
        val name = rule.onNodeWithText("Familia Fernández", useUnmergedTree = true).getUnclippedBoundsInRoot().width
        assertTrue("the name has $name", name > 120.dp)
    }
}
