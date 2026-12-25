package dev.quietinbox.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.SyncProblem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.quietinbox.core.designsystem.R
import dev.quietinbox.core.designsystem.components.DateRangeDialog
import dev.quietinbox.core.designsystem.components.EmptyState
import dev.quietinbox.core.designsystem.components.MonogramAvatar
import dev.quietinbox.core.designsystem.components.QualityTag
import dev.quietinbox.core.designsystem.components.SourceBadge
import dev.quietinbox.core.designsystem.components.TimeFormat
import dev.quietinbox.core.designsystem.components.currentLocale
import dev.quietinbox.core.designsystem.components.mediaLabel
import dev.quietinbox.core.designsystem.components.relativeTime
import dev.quietinbox.core.designsystem.components.rememberAppLabel
import dev.quietinbox.core.designsystem.theme.asWritten
import dev.quietinbox.core.model.SearchNormalizer
import dev.quietinbox.platform.storage.repo.SearchHit

@Composable
fun SearchScreen(
    onOpenConversation: (Long, Long?) -> Unit,
    modifier: Modifier = Modifier,
    /** Set when the search was opened from a conversation and stays inside it. */
    within: Long? = null,
    withinTitle: String? = null,
    onBack: (() -> Unit)? = null,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // The field owns its text. Read back from [state], which is combined on another turn of the loop,
    // fast typing lost letters or put them in the wrong order ("metinge").
    var typed by rememberSaveable { mutableStateOf(viewModel.query) }
    val onType: (String) -> Unit = {
        typed = it
        viewModel.setQuery(it)
    }
    LaunchedEffect(Unit) { viewModel.setQuery(typed) }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    var focused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(within) {
        viewModel.searchWithin(within)
        // "Search in this conversation" was the tap; a second one on the field would be one too many.
        if (within != null && !focused) {
            focused = true
            focus.requestFocus()
        }
    }
    if (pickerOpen) {
        DateRangeDialog(
            onDismiss = { pickerOpen = false },
            onConfirm = { from, to ->
                pickerOpen = false
                viewModel.setDates(from, to)
            },
        )
    }
    Scaffold(modifier = modifier) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            TextField(
                value = typed,
                onValueChange = onType,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).focusRequester(focus),
                placeholder = { Text(stringResource(if (within == null) R.string.search_hint else R.string.conv_search), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = {
                    if (onBack == null) {
                        Icon(Icons.Outlined.Search, null)
                    } else {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                    }
                },
                trailingIcon = {
                    if (typed.isNotEmpty()) IconButton(onClick = { onType("") }) { Icon(Icons.Outlined.Clear, stringResource(R.string.action_close)) }
                },
                singleLine = true,
                shape = SearchBarDefaults.inputFieldShape,
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
            )
            if (within != null) {
                Text(
                    stringResource(R.string.search_only_in, withinTitle ?: stringResource(R.string.analytics_unknown_conversation)),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(RANGES, key = { it.first }) { (range, label) ->
                    FilterChip(selected = state.range == range, onClick = { viewModel.setRange(range) }, label = { Text(stringResource(label)) })
                }
                item {
                    val dates = state.dates
                    val locale = currentLocale()
                    FilterChip(
                        selected = dates != null,
                        onClick = { pickerOpen = true },
                        label = {
                            Text(
                                when {
                                    dates == null -> stringResource(R.string.search_range_dates)
                                    dates.first == dates.second -> TimeFormat.monthDay(dates.first, locale)
                                    else -> TimeFormat.monthDay(dates.first, locale) + " – " + TimeFormat.monthDay(dates.second, locale)
                                },
                            )
                        },
                        leadingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                }
            }
            if (within == null && state.availablePackages.size > 1) {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { FilterChip(selected = state.packages.isEmpty(), onClick = viewModel::clearPackages, label = { Text(stringResource(R.string.search_all_sources)) }) }
                    items(state.availablePackages, key = { it }) { p ->
                        FilterChip(selected = p in state.packages, onClick = { viewModel.togglePackage(p) }, label = { Text(rememberAppLabel(p)) }, leadingIcon = { SourceBadge(p, size = 18.dp, named = true) })
                    }
                }
            }
            when {
                state.vaultLocked -> EmptyState(
                    title = stringResource(R.string.vault_locked_title),
                    body = stringResource(R.string.health_vault_locked),
                    icon = Icons.Outlined.SyncProblem,
                    actions = { TextButton(onClick = viewModel::retryVault) { Text(stringResource(R.string.action_retry)) } },
                )
                state.query.isBlank() -> EmptyState(
                    title = stringResource(R.string.nav_search),
                    body = stringResource(R.string.search_empty_hint),
                    icon = Icons.Outlined.Search,
                )
                state.vaultOpening || (state.searching && !state.searched && !state.failed) -> Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) { LoadingIndicator() }
                state.failed -> EmptyState(
                    title = stringResource(R.string.search_failed_title),
                    body = stringResource(R.string.search_failed_body),
                    icon = Icons.Outlined.SearchOff,
                    actions = { TextButton(onClick = viewModel::retrySearch) { Text(stringResource(R.string.action_retry)) } },
                )
                // "No matches" may only be said once the index really was exhausted. A first page
                // that verified nothing while a cursor survives means the candidate scan budget ran
                // out, and the Load more control lives in the branch below — so this branch used to
                // both make a false claim and hide the only way to continue.
                state.results.isEmpty() && state.next == null -> EmptyState(
                    title = stringResource(R.string.search_no_results, state.query),
                    body = stringResource(R.string.search_empty_hint),
                    icon = Icons.Outlined.SearchOff,
                )
                else -> LazyColumn(contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 96.dp)) {
                    item {
                        // A count is only a count when the index was exhausted. While a cursor
                        // remains, the page has a hundred hits and no idea how many exist.
                        Text(
                            when {
                                state.next == null -> pluralStringResource(R.plurals.search_results_count, state.results.size, state.results.size)
                                state.results.isEmpty() -> stringResource(R.string.search_no_results_yet)
                                else -> stringResource(R.string.search_results_shown, state.results.size)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                    }
                    items(state.results, key = { it.message.id }) { hit ->
                        HitRow(hit, state.query, showConversation = within == null, onClick = { onOpenConversation(hit.message.conversationId, hit.message.id) })
                        HorizontalDivider(Modifier.padding(start = if (within == null) 72.dp else 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                    if (state.next != null) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                if (state.loadingMore) {
                                    LoadingIndicator()
                                } else if (state.loadMoreFailed) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(stringResource(R.string.search_failed_title), color = MaterialTheme.colorScheme.error)
                                        TextButton(onClick = viewModel::loadMore) { Text(stringResource(R.string.action_retry)) }
                                    }
                                } else {
                                    FilledTonalButton(onClick = viewModel::loadMore) { Text(stringResource(R.string.search_load_more)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val RANGES = listOf(
    SearchRange.ALL to R.string.search_range_all,
    SearchRange.TODAY to R.string.search_range_today,
    SearchRange.DAYS_7 to R.string.search_range_7d,
    SearchRange.DAYS_30 to R.string.search_range_30d,
)

/** Characters kept before a match that lies further into the message than the row can show. */
private const val LEAD = 24

/** Where a row starts showing [body] so that a match at [match] is on screen: at the start of a word if one is near. */
internal fun excerptStart(body: String, match: Int): Int {
    if (match <= LEAD * 3) return 0
    val from = match - LEAD
    val space = body.indexOfAny(charArrayOf(' ', '\n'), from)
    if (space in from until match) return space + 1
    // Thai has no spaces: never start with half an emoji or with a vowel sign without its letter.
    var start = if (body[from].isLowSurrogate()) from + 1 else from
    while (start < match && Character.getType(body[start]).toByte() in MARKS) start++
    return start
}

private val MARKS = setOf(Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK)

@Composable
private fun HitRow(hit: SearchHit, query: String, showConversation: Boolean, onClick: () -> Unit) {
    val highlight = MaterialTheme.colorScheme.primary
    val body = hit.message.body
    val annotated = remember(body, query, highlight) {
        val match = SearchNormalizer.findRange(body, SearchNormalizer.normalize(query))
        val start = match?.let { excerptStart(body, it.first) } ?: 0
        buildAnnotatedString {
            if (start > 0) append("…")
            append(body.substring(start))
            if (match != null) {
                val shift = (if (start > 0) 1 else 0) - start
                addStyle(SpanStyle(fontWeight = FontWeight.Bold, color = highlight), match.first + shift, match.last + 1 + shift)
            }
        }
    }
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = if (showConversation) {
            { MonogramAvatar(hit.conversationTitle, hit.identityKey ?: hit.packageName, size = 40.dp) }
        } else {
            null
        },
        overlineContent = if (showConversation) {
            {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SourceBadge(hit.packageName, size = 14.dp)
                    Text(hit.conversationTitle ?: stringResource(R.string.analytics_unknown_conversation), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            null
        },
        headlineContent = {
            Text(
                annotated,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium.asWritten(),
            )
        },
        supportingContent = {
            // A hit on a photo's caption used to render as plain text, with no sign that the
            // message carries an image at all (S9).
            FlowRow(itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                hit.message.senderName?.let { Text(it, style = MaterialTheme.typography.labelSmall.asWritten()) }
                mediaLabel(hit.message.mediaState)?.let { QualityTag(it.text, it.icon, it.tint) }
            }
        },
        trailingContent = { Text(relativeTime(hit.message.sortKey), style = MaterialTheme.typography.labelSmall) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
    )
}
