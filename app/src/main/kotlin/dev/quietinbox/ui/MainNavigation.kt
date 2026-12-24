package dev.quietinbox.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.window.core.layout.WindowSizeClass
import dev.quietinbox.core.designsystem.R
import dev.quietinbox.core.designsystem.components.EmptyState
import dev.quietinbox.core.designsystem.components.readableExportText
import dev.quietinbox.feature.analytics.AnalyticsScreen
import dev.quietinbox.feature.conversation.ConversationScreen
import dev.quietinbox.feature.health.HealthScreen
import dev.quietinbox.feature.inbox.InboxScreen
import dev.quietinbox.feature.search.SearchScreen
import dev.quietinbox.feature.settings.SettingsScreen
import dev.quietinbox.feature.settings.backupResultText
import dev.quietinbox.feature.settings.backupRunningText
import dev.quietinbox.feature.settings.hasToBeRead
import dev.quietinbox.platform.backup.BackupState
import dev.quietinbox.platform.backup.ReadableExportResult
import dev.quietinbox.platform.backup.ReadableExportState
import kotlinx.serialization.Serializable

@Serializable data object InboxRoute : NavKey
@Serializable data object SearchRoute : NavKey
@Serializable data object AnalyticsRoute : NavKey
@Serializable data object HealthRoute : NavKey
@Serializable data object SettingsRoute : NavKey
@Serializable data class ConversationRoute(
    val id: Long,
    /** A search hit to land on, instead of the newest message. Null for every other entry point. */
    val messageId: Long? = null,
) : NavKey

/** Search inside one conversation; [title] is what the screen calls it. */
@Serializable data class ConversationSearchRoute(val id: Long, val title: String?) : NavKey

private data class TopLevel(val route: NavKey, val label: Int, val icon: ImageVector, val selectedIcon: ImageVector)

private val topLevel = listOf(
    TopLevel(InboxRoute, R.string.nav_inbox, Icons.Outlined.Inbox, Icons.Filled.Inbox),
    TopLevel(SearchRoute, R.string.nav_search, Icons.Outlined.Search, Icons.Filled.Search),
    TopLevel(AnalyticsRoute, R.string.nav_analytics, Icons.Outlined.Insights, Icons.Filled.Insights),
    TopLevel(HealthRoute, R.string.nav_health, Icons.Outlined.Sensors, Icons.Filled.Sensors),
    TopLevel(SettingsRoute, R.string.nav_settings, Icons.Outlined.Settings, Icons.Filled.Settings),
)

/**
 * Where the user is: the back stack, and what each page on it saved and loaded. Locking the app
 * takes the pages off the screen; whoever remembers this above the lock finds the open
 * conversation, the search and a chosen restore file again afterwards.
 */
@Stable
class Pages internal constructor(val backStack: NavBackStack<NavKey>, val keepers: List<NavEntryDecorator<NavKey>>)

@Composable
fun rememberPages(): Pages {
    val backStack = rememberNavBackStack(InboxRoute)
    val saved = rememberSaveableStateHolderNavEntryDecorator<NavKey>()
    val viewModels = rememberViewModelStoreNavEntryDecorator<NavKey>()
    return remember(backStack, saved, viewModels) { Pages(backStack, listOf(saved, viewModels)) }
}

/**
 * Navigation 3 back stack with a bottom bar on compact windows, a wide rail from medium windows up,
 * and a list-detail scene so the inbox and a conversation sit side by side on tablets and unfolded
 * devices (plan section 12).
 *
 * The two decisions have different breakpoints and used to share one. The rail replaces the bottom
 * bar at medium (600dp), which is the Material guidance. Two panes only appear at expanded (840dp):
 * `rememberListDetailSceneStrategy` defaults to `calculatePaneScaffoldDirective`, which allows one
 * horizontal partition for compact *and* medium and two only from expanded. Deriving both from
 * 600dp meant that between 600dp and 839dp — a small tablet, a landscape phone, a split-window pane
 * — the conversation filled the window alone while the code believed the inbox was still beside it,
 * so it drew no back arrow. The system back gesture still worked, but the only visible way out was
 * the rail (FT-02).
 */
@Composable
fun MainNavigation(pages: Pages, export: ReadableExportState, onExportResultShown: () -> Unit, backup: BackupState, onBackupResultShown: () -> Unit) {
    val backStack = pages.backStack
    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    val railLayout = windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
    val twoPane = windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
    val current = backStack.lastOrNull()
    val currentTop = backStack.lastOrNull { key -> topLevel.any { it.route == key } } ?: InboxRoute
    // Two panes are not enough on their own: only the inbox is a list pane, so a conversation
    // opened from search or activity fills the window even at expanded width and needs its back
    // arrow. Hiding it whenever the window was wide was the same defect FT-02 fixed, one route over.
    val besideList = twoPane && backStack.getOrNull(backStack.lastIndex - 1) is InboxRoute
    val showChrome = (current !is ConversationRoute && current !is ConversationSearchRoute) || twoPane

    fun goTop(route: NavKey) {
        if (backStack.lastOrNull() == route) return
        backStack.clear()
        if (route != InboxRoute) backStack.add(InboxRoute)
        backStack.add(route)
    }

    val listDetail = rememberListDetailSceneStrategy<NavKey>()
    val display: @Composable (Modifier) -> Unit = { modifier ->
        NavDisplay(
            backStack = backStack,
            modifier = modifier,
            onBack = { backStack.removeLastOrNull() },
            entryDecorators = pages.keepers,
            sceneStrategies = listOf(listDetail),
            entryProvider = entryProvider {
                entry<InboxRoute>(
                    metadata = ListDetailSceneStrategy.listPane(
                        detailPlaceholder = {
                            EmptyState(
                                title = stringResource(R.string.detail_placeholder_title),
                                body = stringResource(R.string.detail_placeholder_body),
                                icon = Icons.Outlined.Forum,
                            )
                        },
                    ),
                ) {
                    InboxScreen(
                        onOpenConversation = { id ->
                            if (backStack.lastOrNull() is ConversationRoute) backStack.removeLastOrNull()
                            backStack.add(ConversationRoute(id))
                        },
                        onOpenHealth = { goTop(HealthRoute) },
                    )
                }
                entry<ConversationRoute>(metadata = ListDetailSceneStrategy.detailPane()) { key ->
                    ConversationScreen(
                        conversationId = key.id,
                        messageId = key.messageId,
                        onBack = { backStack.removeLastOrNull() },
                        showBackButton = !besideList,
                        onSearch = { title -> backStack.add(ConversationSearchRoute(key.id, title)) },
                    )
                }
                entry<ConversationSearchRoute> { key ->
                    SearchScreen(
                        onOpenConversation = { conversationId, messageId -> backStack.add(ConversationRoute(conversationId, messageId)) },
                        within = key.id,
                        withinTitle = key.title,
                        onBack = { backStack.removeLastOrNull() },
                    )
                }
                entry<SearchRoute> {
                    SearchScreen(onOpenConversation = { conversationId, messageId -> backStack.add(ConversationRoute(conversationId, messageId)) })
                }
                entry<AnalyticsRoute> {
                    AnalyticsScreen(onOpenConversation = { backStack.add(ConversationRoute(it)) })
                }
                entry<HealthRoute> { HealthScreen() }
                entry<SettingsRoute> {
                    SettingsScreen(onDeletedEverything = { goTop(InboxRoute) })
                }
            },
        )
    }

    val bottomBar = !railLayout && showChrome
    val fileMessage: @Composable BoxScope.() -> Unit = {
        FileMessage(
            export = export,
            onExportResultShown = onExportResultShown,
            backup = backup,
            onBackupResultShown = onBackupResultShown,
            // On the page they are started from both say that they run; there only the result is news.
            showRunning = current !is SettingsRoute,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .then(if (bottomBar) Modifier else Modifier.navigationBarsPadding())
                // The conversation has its own toolbar down there, which has to stay in reach.
                .padding(bottom = if (current is ConversationRoute) CONVERSATION_TOOLBAR else 0.dp),
        )
    }

    if (railLayout) {
        Row(Modifier.fillMaxSize()) {
            val labelSize = navigationLabelSize(RAIL_LABEL_WIDTH)
            NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                for (item in topLevel) {
                    NavigationRailItem(
                        selected = currentTop == item.route,
                        onClick = { goTop(item.route) },
                        icon = { Icon(if (currentTop == item.route) item.selectedIcon else item.icon, contentDescription = null) },
                        label = { NavigationLabel(item.label, labelSize) },
                    )
                }
            }
            Box(Modifier.weight(1f)) {
                display(Modifier.fillMaxSize())
                fileMessage()
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                display(Modifier.fillMaxSize())
                fileMessage()
            }
            if (bottomBar) {
                BoxWithConstraints {
                    val labelSize = navigationLabelSize((maxWidth - BAR_ITEM_SPACING * (topLevel.size - 1)) / topLevel.size - 8.dp)
                    NavigationBar(Modifier.fillMaxWidth(), containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        for (item in topLevel) {
                            NavigationBarItem(
                                selected = currentTop == item.route,
                                onClick = { goTop(item.route) },
                                icon = { Icon(if (currentTop == item.route) item.selectedIcon else item.icon, contentDescription = null) },
                                label = { NavigationLabel(item.label, labelSize) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * A backup, a restore and a readable export go on when their page is left, so this is where it is
 * said that one runs and how it ended: over every page, and again after unlocking when the app was
 * locked meanwhile. Only one of them runs at a time.
 */
@Composable
private fun FileMessage(
    export: ReadableExportState,
    onExportResultShown: () -> Unit,
    backup: BackupState,
    onBackupResultShown: () -> Unit,
    showRunning: Boolean,
    modifier: Modifier = Modifier,
) {
    val snackbar = remember { SnackbarHostState() }
    val backupResult = backup.result
    val exportResult = export.result
    val running = backup.running
    val ended = backupResult ?: exportResult
    val text = when {
        backupResult != null -> backupResultText(backupResult)
        exportResult != null -> readableExportText((exportResult as? ReadableExportResult.Done)?.messages)
        !showRunning -> null
        running != null -> backupRunningText(running)
        export.running -> stringResource(R.string.readable_export_running)
        else -> null
    }
    val hasToBeRead = backupResult?.hasToBeRead ?: (exportResult is ReadableExportResult.Failed)
    LaunchedEffect(ended, text) {
        if (text == null) return@LaunchedEffect
        // While it runs the line stays; the result replaces it. "Done" leaves by itself.
        val stays = ended == null || hasToBeRead
        snackbar.showSnackbar(text, withDismissAction = ended != null && hasToBeRead, duration = if (stays) SnackbarDuration.Indefinite else SnackbarDuration.Long)
        when {
            backupResult != null -> onBackupResultShown()
            exportResult != null -> onExportResultShown()
        }
    }
    SnackbarHost(snackbar, modifier)
}

/**
 * One size for every label of the bar or the rail: the largest at which the widest still fits
 * [itemWidth]. "Configurações" is wider than a fifth of a phone, and labels that shrink one by one
 * stand beside each other in five sizes. Neither the largest nor the smallest size grows with the
 * font setting: the place does not grow either.
 */
@Composable
private fun navigationLabelSize(itemWidth: Dp): TextUnit {
    val labels = topLevel.map { stringResource(it.label) }
    val style = MaterialTheme.typography.labelMedium.copy(letterSpacing = LABEL_SPACING)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(labels, itemWidth, style, density) {
        with(density) {
            val largest = minOf(style.fontSize.toDp(), LARGEST_LABEL)
            val widest = labels.maxOf { measurer.measure(it, style.copy(fontSize = largest.toSp()), softWrap = false, maxLines = 1).size.width }
            (largest * minOf(1f, itemWidth.toPx() / widest)).coerceAtLeast(SMALLEST_LABEL).toSp()
        }
    }
}

@Composable
private fun NavigationLabel(label: Int, size: TextUnit) {
    Text(stringResource(label), fontSize = size, letterSpacing = LABEL_SPACING, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
}

private val LARGEST_LABEL = 16.dp
private val SMALLEST_LABEL = 9.dp

/** Relative to the letters. The theme's is in sp: it grew with the font setting while the letters shrank. */
private val LABEL_SPACING = 0.02.em

/** The conversation's floating toolbar and its distance from the edge. */
private val CONVERSATION_TOOLBAR = 80.dp

/** Material's rail, less a little air on both sides. */
private val RAIL_LABEL_WIDTH = 72.dp

/** Between two items of Material's bottom bar. */
private val BAR_ITEM_SPACING = 8.dp
