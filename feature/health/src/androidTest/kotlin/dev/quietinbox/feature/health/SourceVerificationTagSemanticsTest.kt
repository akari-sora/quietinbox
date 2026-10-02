package dev.quietinbox.feature.health

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.quietinbox.core.designsystem.R
import dev.quietinbox.core.designsystem.components.SourceVerificationTag
import dev.quietinbox.core.designsystem.theme.QuietInboxTheme
import dev.quietinbox.core.model.KnownSources
import dev.quietinbox.core.model.SourceConfiguration
import dev.quietinbox.core.model.SourceVerificationTier
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

/**
 * Rendered semantics tests for RS-04 UI (round 49):
 * Verifies that SourceVerificationTag accurately renders the appropriate tier text,
 * and that adapters with only synthetic fixtures render the honest SYNTHETIC_ONLY
 * label rather than claiming real-device verified status or the old health_known_source.
 */
class SourceVerificationTagSemanticsTest {

    @get:Rule
    val rule = createComposeRule()

    private val res = InstrumentationRegistry.getInstrumentation().targetContext
    private val verifiedLabel = res.getString(R.string.source_tier_verified)
    private val syntheticOnlyLabel = res.getString(R.string.source_tier_synthetic_only)
    private val untestedLabel = res.getString(R.string.source_tier_untested)
    private val knownSourceLabel = res.getString(R.string.health_known_source)

    @Test
    fun syntheticOnlyTierRendersSyntheticOnlyTextAndNotVerifiedOrSupportedSource(): Unit {
        rule.setContent {
            QuietInboxTheme {
                SourceVerificationTag(SourceVerificationTier.SYNTHETIC_ONLY)
            }
        }

        // Exactly one node has the synthetic-only label
        rule.onAllNodes(hasText(syntheticOnlyLabel)).assertCountEquals(1)
        // Must NOT render as verified or the old supported source
        rule.onAllNodes(hasText(verifiedLabel)).assertCountEquals(0)
        rule.onAllNodes(hasText(knownSourceLabel)).assertCountEquals(0)
    }

    @Test
    fun realDevicePassedTierRendersVerifiedText(): Unit {
        rule.setContent {
            QuietInboxTheme {
                SourceVerificationTag(SourceVerificationTier.REAL_DEVICE_PASSED)
            }
        }

        rule.onAllNodes(hasText(verifiedLabel)).assertCountEquals(1)
        rule.onAllNodes(hasText(syntheticOnlyLabel)).assertCountEquals(0)
    }

    @Test
    fun untestedTierRendersUntestedText(): Unit {
        rule.setContent {
            QuietInboxTheme {
                SourceVerificationTag(SourceVerificationTier.UNTESTED)
            }
        }

        rule.onAllNodes(hasText(untestedLabel)).assertCountEquals(1)
        rule.onAllNodes(hasText(syntheticOnlyLabel)).assertCountEquals(0)
        rule.onAllNodes(hasText(verifiedLabel)).assertCountEquals(0)
    }

    @Test
    fun aSourceRowOnANarrowPhoneShowsTheWholeTierLabel(): Unit {
        rule.setContent {
            QuietInboxTheme {
                Box(Modifier.width(360.dp)) {
                    SourceRow(
                        SourceConfiguration(
                            packageName = KnownSources.WHATSAPP,
                            displayName = "WhatsApp",
                            enabled = true,
                            paused = false,
                            retentionDays = null,
                            mediaEnabled = false,
                            addedAtEpochMs = 0L,
                            adapterId = null,
                            verificationTier = SourceVerificationTier.SYNTHETIC_ONLY,
                        ),
                        onEnabled = {},
                        onPaused = {},
                        onRemove = {},
                    )
                }
            }
        }

        val label = rule.onNodeWithText(syntheticOnlyLabel, useUnmergedTree = true)
        label.assertIsDisplayed()
        val layouts = mutableListOf<TextLayoutResult>()
        label.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse("the tier label is cut short", layouts.single().isLineEllipsized(0))
        // TalkBack reads the merged row before its controls; the tier must be part of it.
        rule.onNodeWithText("WhatsApp").assert(
            SemanticsMatcher("the row announces the tier") {
                it.config.getOrNull(SemanticsProperties.StateDescription)?.contains(syntheticOnlyLabel) == true
            },
        )
        // ...and not a second time from the visible label after the controls.
        rule.onNode(hasText(syntheticOnlyLabel)).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.HideFromAccessibility))
    }

    @Test
    fun addSourceSheetRendersHonestTierForSyntheticAndVerifiedSources(): Unit {
        val testApps = listOf(
            InstalledApp(
                packageName = "com.whatsapp",
                label = "WhatsApp",
                hasAdapter = true,
            ),
            InstalledApp(
                packageName = "dev.quietinbox.app.debug",
                label = "Synthetic Publisher",
                hasAdapter = true,
                tier = SourceVerificationTier.REAL_DEVICE_PASSED,
            ),
        )

        rule.setContent {
            QuietInboxTheme {
                AddSourceSheet(
                    onDismiss = {},
                    search = { testApps },
                    onAdd = {},
                )
            }
        }

        // WhatsApp has synthetic only label, NOT verified
        rule.onAllNodes(hasText(syntheticOnlyLabel)).assertCountEquals(1)
        // Synthetic publisher has verified label
        rule.onAllNodes(hasText(verifiedLabel)).assertCountEquals(1)
        // Neither renders old supported source label
        rule.onAllNodes(hasText(knownSourceLabel)).assertCountEquals(0)
    }
}
