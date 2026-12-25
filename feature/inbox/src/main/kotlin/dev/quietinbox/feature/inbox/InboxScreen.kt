package dev.quietinbox.feature.inbox

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.SyncProblem
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.quietinbox.core.designsystem.R
import dev.quietinbox.core.designsystem.components.DialogBody
import dev.quietinbox.core.designsystem.components.EmptyState
import dev.quietinbox.core.designsystem.components.LoadingScreen
import dev.quietinbox.core.designsystem.components.MonogramAvatar
import dev.quietinbox.core.designsystem.components.NoticeBanner
import dev.quietinbox.core.designsystem.components.QualityTag
import dev.quietinbox.core.designsystem.components.SourceBadge
import dev.quietinbox.core.designsystem.components.TimeFormat
import dev.quietinbox.core.designsystem.components.currentLocale
import dev.quietinbox.core.designsystem.components.identityLabel
import dev.quietinbox.core.designsystem.components.rememberAppLabel
import dev.quietinbox.core.designsystem.components.relativeTime
import dev.quietinbox.core.designsystem.theme.QualityColors
import dev.quietinbox.core.designsystem.theme.asWritten
import dev.quietinbox.core.model.Conversation
import dev.quietinbox.core.model.IdentityConfidence
import dev.quietinbox.core.model.ListenerState
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun InboxScreen(
    onOpenConversation: (Long) -> Unit,
    onOpenHealth: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: InboxViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    LifecycleResumeEffect(Unit) {
        viewModel.refreshPermission()
        onPauseOrDispose { }
    }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.sendTestNotification()
    }
    val sendTest: () -> Unit = {
        if (Build.VERSION.SDK_INT >= 33 && !viewModel.canPostNotifications()) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.sendTestNotification()
        }
    }

    var pendingDelete by remember { mutableStateOf<Conversation?>(null) }
    val collapsed by remember(scrollBehavior) { derivedStateOf { scrollBehavior.state.collapsedFraction > 0.5f } }

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text(stringResource(if (state.filter.archived) R.string.inbox_filter_archived else R.string.inbox_title)) },
                subtitle = {
                    Text(
                        summaryLine(state),
                        // Three with the largest text; the collapsed bar has room for one under its title.
                        maxLines = if (collapsed) 1 else 3,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer),
            )
        },
    ) { padding ->
        if (state.loading) {
            LoadingScreen(Modifier.padding(padding))
            return@Scaffold
        }
        InboxList(
            state = state,
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 96.dp),
            onOpenConversation = onOpenConversation,
            onOpenHealth = onOpenHealth,
            onTogglePackage = viewModel::togglePackage,
            onAll = viewModel::clearPackages,
            onArchived = viewModel::setArchived,
            onUnviewed = viewModel::setUnviewedOnly,
            onPin = { viewModel.setPinned(it.id, !it.pinned) },
            onArchive = { viewModel.setArchivedConversation(it.id, !it.archived) },
            onDelete = { pendingDelete = it },
            openListenerSettings = { viewModel.openListenerSettings(context) },
            sendTest = sendTest,
        )
    }

    pendingDelete?.let { c ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.inbox_delete_title)) },
            text = { DialogBody { Text(stringResource(R.string.inbox_delete_body)) } },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteConversation(c.id); pendingDelete = null }) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** What is under the title: the notices, the filters, and the conversations or why there are none. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun InboxList(
    state: InboxUiState,
    contentPadding: PaddingValues,
    onOpenConversation: (Long) -> Unit,
    onOpenHealth: () -> Unit,
    onTogglePackage: (String) -> Unit,
    onAll: () -> Unit,
    onArchived: (Boolean) -> Unit,
    onUnviewed: (Boolean) -> Unit,
    onPin: (Conversation) -> Unit,
    onArchive: (Conversation) -> Unit,
    onDelete: (Conversation) -> Unit,
    openListenerSettings: () -> Boolean,
    sendTest: () -> Unit,
) {
    var settingsMissing by remember { mutableStateOf(false) }
    val gapText = gapSummary(state)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        item(key = "banner") { HealthBanner(state, onOpenHealth) }
        // The gap sentence used to share the two-line subtitle with the counts, so the part that
        // says a window was missed was the part the ellipsis ate. It gets its own banner.
        if (gapText != null) {
            item(key = "gap") {
                NoticeBanner(
                    text = gapText,
                    icon = Icons.Outlined.Timeline,
                    action = { TextButton(onClick = onOpenHealth) { Text(stringResource(R.string.nav_health)) } },
                )
            }
        }
        if (state.counts.summaries > 0) {
            item(key = "summaries") {
                NoticeBanner(
                    text = pluralStringResource(R.plurals.inbox_banner_summaries, state.counts.summaries, state.counts.summaries),
                    icon = Icons.Outlined.Inbox,
                )
            }
        }
        // Nothing is known about the copies while the vault is closed: "Nothing captured yet" or a
        // choice of filters would say that they are gone. The banner leads to Retry and Start over.
        if (state.vaultLocked) return@LazyColumn
        item(key = "filters") {
            SourceFilters(
                packages = state.availablePackages,
                selected = state.filter.packages,
                archived = state.filter.archived,
                unviewed = state.filter.unviewed,
                onToggle = onTogglePackage,
                onAll = onAll,
                onArchived = onArchived,
                onUnviewed = onUnviewed,
            )
        }
        if (state.conversations.isEmpty()) {
            item(key = "empty") {
                // "Nothing captured yet" is only true when nothing is filtered. A vault full of
                // read conversations must not be told it has never captured anything, and the
                // send-a-test prompt makes no sense when a filter is what emptied the list.
                val noSources = state.listenerGranted && state.activeSources == 0 && !state.onlyPausedSources
                val filtered = state.filter.archived || state.filter.unviewed || state.filter.packages.isNotEmpty()
                EmptyState(
                    title = stringResource(
                        when {
                            state.filter.archived -> R.string.inbox_empty_archived_title
                            state.filter.unviewed -> R.string.inbox_empty_unviewed_title
                            state.filter.packages.isNotEmpty() -> R.string.inbox_empty_filtered_title
                            noSources -> R.string.inbox_no_sources_title
                            else -> R.string.inbox_empty_title
                        },
                    ),
                    body = if (filtered) "" else stringResource(if (noSources) R.string.inbox_no_sources_body else R.string.inbox_empty_body),
                    icon = Icons.Outlined.Inbox,
                    actions = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!state.listenerGranted && !filtered) {
                                if (settingsMissing) {
                                    Text(stringResource(R.string.listener_settings_manual), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                }
                                Button(onClick = { settingsMissing = !openListenerSettings() }) {
                                    Icon(Icons.Outlined.LockOpen, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.inbox_grant_access))
                                }
                            }
                            if (noSources && !filtered) {
                                Button(onClick = onOpenHealth) { Text(stringResource(R.string.inbox_choose_sources)) }
                            }
                            if (!filtered) {
                                FilledTonalButton(onClick = sendTest, enabled = state.listenerGranted) {
                                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.inbox_send_test))
                                }
                            }
                        }
                    },
                )
            }
        } else {
            items(state.conversations, key = { it.id }) { c ->
                ConversationRow(
                    conversation = c,
                    onClick = { onOpenConversation(c.id) },
                    onPin = { onPin(c) },
                    onArchive = { onArchive(c) },
                    onDelete = { onDelete(c) },
                    modifier = Modifier.animateItem(),
                )
                HorizontalDivider(modifier = Modifier.padding(start = 84.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
        }
    }
}

@Composable
internal fun summaryLine(state: InboxUiState): String {
    // "0 messages saved" would be false: they are there and cannot be read, or not yet.
    if (state.vaultLocked) return stringResource(R.string.vault_locked_title)
    if (state.loading) return ""
    // Two plurals, not one string with two counts: English needs "1 message" and "1 observation"
    // singular, and the sentence about uncertain identity is dropped entirely when there is none of it
    // rather than read "plus 0 observations".
    val saved = state.counts.messages - state.counts.ambiguous
    val savedText = pluralStringResource(R.plurals.inbox_summary_saved, saved, saved)
    val base = if (state.counts.ambiguous == 0) {
        savedText
    } else {
        stringResource(
            R.string.inbox_summary_join,
            savedText,
            pluralStringResource(R.plurals.inbox_summary_uncertain, state.counts.ambiguous, state.counts.ambiguous),
        )
    }
    return base
}

/** The honesty line for the newest gap, or null when the vault has recorded none. */
@Composable
private fun gapSummary(state: InboxUiState): String? {
    val gap = state.latestGap ?: return null
    return if (gap.startEpochMs != null) {
        stringResource(
            R.string.inbox_summary_gap,
            TimeFormat.moment(gap.startEpochMs!!, locale = currentLocale()),
            gap.endEpochMs?.let { TimeFormat.spanEnd(gap.startEpochMs, it, locale = currentLocale()) } ?: stringResource(R.string.health_gap_open),
        )
    } else {
        stringResource(R.string.inbox_summary_gap_unknown)
    }
}

@Composable
private fun HealthBanner(state: InboxUiState, onOpenHealth: () -> Unit) {
    when {
        state.vaultLocked -> NoticeBanner(
            text = stringResource(R.string.inbox_banner_locked),
            icon = Icons.Outlined.SyncProblem,
            container = MaterialTheme.colorScheme.errorContainer,
            content = MaterialTheme.colorScheme.onErrorContainer,
            action = { TextButton(onClick = onOpenHealth) { Text(stringResource(R.string.nav_health)) } },
        )
        !state.listenerGranted -> NoticeBanner(
            text = stringResource(R.string.inbox_banner_not_granted),
            icon = Icons.Outlined.NotificationsOff,
            action = { TextButton(onClick = onOpenHealth) { Text(stringResource(R.string.nav_health)) } },
        )
        state.capture.shownState == ListenerState.DEGRADED -> NoticeBanner(
            text = if (state.capture.overflowCount > 0 && !state.capture.writesFailing) stringResource(R.string.health_degraded_overflow) else stringResource(R.string.inbox_banner_degraded),
            icon = Icons.Outlined.ErrorOutline,
            container = MaterialTheme.colorScheme.errorContainer,
            content = MaterialTheme.colorScheme.onErrorContainer,
            action = { TextButton(onClick = onOpenHealth) { Text(stringResource(R.string.nav_health)) } },
        )
        // An app that is chosen and paused is not saved either, but "no app is chosen" is not why.
        state.capture.listenerState == ListenerState.PAUSED || (state.onlyPausedSources && state.capture.listenerState == ListenerState.CONNECTED) -> NoticeBanner(
            text = stringResource(R.string.inbox_banner_paused),
            icon = Icons.Outlined.PauseCircle,
            container = MaterialTheme.colorScheme.secondaryContainer,
            content = MaterialTheme.colorScheme.onSecondaryContainer,
            action = { TextButton(onClick = onOpenHealth) { Text(stringResource(R.string.nav_health)) } },
        )
        state.capture.listenerState == ListenerState.GRANTED_DISCONNECTED || state.capture.listenerState == ListenerState.RECONNECTING -> NoticeBanner(
            text = stringResource(R.string.inbox_banner_disconnected),
            icon = Icons.Outlined.SyncProblem,
            container = MaterialTheme.colorScheme.secondaryContainer,
            content = MaterialTheme.colorScheme.onSecondaryContainer,
        )
        state.activeSources == 0 -> NoticeBanner(
            text = stringResource(R.string.inbox_status_no_sources),
            icon = Icons.Outlined.NotificationsOff,
            action = { TextButton(onClick = onOpenHealth) { Text(stringResource(R.string.inbox_choose_sources)) } },
        )
        state.activeSources != null -> SavingStatus(state.lastSavedAtEpochMs, onOpenHealth)
    }
}

/**
 * "Is it working?" answered without leaving the inbox. Shown only when nothing above applies, so it
 * never claims to save while access is off, capture or every app is paused, no app is chosen or the
 * vault takes nothing.
 */
@Composable
private fun SavingStatus(lastSavedAtEpochMs: Long?, onOpenHealth: () -> Unit) {
    // The time since the last copy has to move on while the screen stays open.
    val now by produceState(System.currentTimeMillis(), lastSavedAtEpochMs) {
        while (true) {
            value = System.currentTimeMillis()
            delay(30_000)
        }
    }
    val last = lastSavedAtEpochMs?.let { stringResource(R.string.inbox_status_last_copy, relativeTime(it, now)) } ?: stringResource(R.string.inbox_status_no_copy)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpenHealth).heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = QualityColors.verified, modifier = Modifier.size(20.dp))
        Text(stringResource(R.string.inbox_status_on) + " · " + last, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = stringResource(R.string.nav_health), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SourceFilters(
    packages: List<String>,
    selected: Set<String>,
    archived: Boolean,
    unviewed: Boolean,
    onToggle: (String) -> Unit,
    onAll: () -> Unit,
    onArchived: (Boolean) -> Unit,
    onUnviewed: (Boolean) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            FilterChip(
                selected = selected.isEmpty() && !archived && !unviewed,
                onClick = { onAll(); onArchived(false); onUnviewed(false) },
                label = { Text(stringResource(R.string.inbox_filter_all)) },
            )
        }
        item {
            FilterChip(
                selected = unviewed,
                onClick = { onUnviewed(!unviewed) },
                label = { Text(stringResource(R.string.inbox_unviewed)) },
            )
        }
        items(packages, key = { it }) { pkg ->
            val label = rememberAppLabel(pkg)
            FilterChip(
                selected = pkg in selected,
                onClick = { onToggle(pkg) },
                label = { Text(label) },
                leadingIcon = { SourceBadge(pkg, size = 18.dp, named = true) },
            )
        }
        item {
            FilterChip(
                selected = archived,
                onClick = { onArchived(!archived) },
                label = { Text(stringResource(R.string.inbox_filter_archived)) },
                leadingIcon = { Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
    conversation: Conversation,
    onClick: () -> Unit,
    onPin: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    val unviewedLabel = stringResource(R.string.inbox_unviewed)
    val title = conversation.title ?: stringResource(R.string.analytics_unknown_conversation)
    val identity = identityLabel(conversation.identityConfidence)
    Box(modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = { menu = true })
                // The unviewed signal was a coloured dot, a bold title and a tinted time — all of
                // them invisible to a screen reader, which CONTRIBUTING.md's "colour is never the
                // only signal" rule covers too (A11Y-03).
                .semantics { if (conversation.hasUnviewed) stateDescription = unviewedLabel }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box {
                MonogramAvatar(label = conversation.title, key = conversation.identityKey, size = 52.dp)
                SourceBadge(
                    packageName = conversation.scope.packageName,
                    size = 20.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        // Past the edge of the circle, or it covers the second of two letters.
                        .offset(x = 4.dp, y = 4.dp)
                        .background(MaterialTheme.colorScheme.surface, CircleShape)
                        .padding(1.5.dp),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (conversation.isGroup == true) {
                        Icon(Icons.Outlined.Group, contentDescription = stringResource(R.string.inbox_group), modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (conversation.scope.profileKey != PRIMARY_PROFILE) {
                        Icon(Icons.Outlined.Work, contentDescription = stringResource(R.string.inbox_work_profile), modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium.asWritten(),
                        fontWeight = if (conversation.hasUnviewed) FontWeight.Bold else FontWeight.Medium,
                        // Large text leaves room for a first name; the rest of it is on the next line.
                        maxLines = if (LocalDensity.current.fontScale >= 1.3f) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (conversation.pinned) {
                        Icon(Icons.Filled.PushPin, contentDescription = stringResource(R.string.inbox_pinned), modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Text(
                    previewLine(conversation.title, conversation.lastSenderName, conversation.lastMessagePreview),
                    style = MaterialTheme.typography.bodyMedium.copy(hyphens = Hyphens.None),
                    color = if (conversation.hasUnviewed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                AnimatedVisibility(visible = conversation.identityConfidence != IdentityConfidence.VERIFIED_SOURCE_ID || conversation.ambiguousCount > 0) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 2.dp)) {
                        if (conversation.identityConfidence != IdentityConfidence.VERIFIED_SOURCE_ID) {
                            QualityTag(identity.text, identity.icon, identity.tint)
                        }
                        if (conversation.ambiguousCount > 0) {
                            QualityTag(
                                pluralStringResource(R.plurals.ambiguous_count_plural, conversation.ambiguousCount, conversation.ambiguousCount),
                                Icons.Outlined.ContentCopy,
                                QualityColors.uncertain,
                            )
                        }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    relativeTime(conversation.lastActivityEpochMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (conversation.hasUnviewed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (conversation.hasUnviewed) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(if (conversation.pinned) R.string.action_unpin else R.string.action_pin)) },
                leadingIcon = { Icon(Icons.Outlined.PushPin, null) },
                onClick = { menu = false; onPin() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(if (conversation.archived) R.string.action_unarchive else R.string.action_archive)) },
                leadingIcon = { Icon(if (conversation.archived) Icons.Outlined.Unarchive else Icons.Outlined.Archive, null) },
                onClick = { menu = false; onArchive() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                onClick = { menu = false; onDelete() },
            )
        }
    }
    Spacer(Modifier.height(0.dp))
}

/** `UserHandle.hashCode()` of the device owner; anything else is a work (or secondary) profile. */
private const val PRIMARY_PROFILE = "user:0"

/**
 * The last message, with its sender unless the row is already headed by that name. Name and message
 * keep their own direction: an English message in an Arabic inbox (or the other way round) otherwise
 * has its full stop at the wrong end.
 */
internal fun previewLine(title: String?, sender: String?, body: String?): String {
    // A null preview has no visible message. An empty body is an attachment without a caption.
    val message = isolated(if (body == "") "📎" else body.orEmpty())
    return if (sender == null || sender == title) message else "${isolated(sender)}: $message"
}

/** First-strong isolate: the text takes its direction from itself and does not disturb its neighbours. */
private fun isolated(text: String): String = if (text.isEmpty()) text else "\u2068$text\u2069"
