package dev.quietinbox.ui

import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.quietinbox.core.designsystem.R
import dev.quietinbox.core.designsystem.components.LoadingScreen
import dev.quietinbox.core.designsystem.theme.QuietInboxTheme
import dev.quietinbox.core.designsystem.theme.QuietThemeMode
import dev.quietinbox.feature.onboarding.OnboardingScreen
import dev.quietinbox.platform.backup.BackupService
import dev.quietinbox.platform.backup.BackupState
import dev.quietinbox.platform.backup.ReadableExportService
import dev.quietinbox.platform.backup.ReadableExportState
import dev.quietinbox.platform.storage.settings.AppSettings
import dev.quietinbox.platform.storage.settings.SettingsRepository
import dev.quietinbox.platform.storage.settings.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(
    settings: SettingsRepository,
    val lock: LockController,
    private val readable: ReadableExportService,
    private val backups: BackupService,
) : ViewModel() {
    val export: StateFlow<ReadableExportState> = readable.state
    fun exportResultShown() = readable.resultShown()

    val backup: StateFlow<BackupState> = backups.state
    fun backupResultShown() = backups.resultShown()

    val settings: StateFlow<AppSettings?> = settings.settings.map { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun QuietInboxApp(activity: FragmentActivity, viewModel: AppViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val locked by viewModel.lock.locked.collectAsStateWithLifecycle()
    val s = settings
    val mode = when (s?.themeMode) {
        ThemeMode.LIGHT -> QuietThemeMode.LIGHT
        ThemeMode.DARK -> QuietThemeMode.DARK
        else -> QuietThemeMode.SYSTEM
    }
    // System bar icon contrast must follow the app theme, not only the OS dark-mode flag.
    val systemDark = isSystemInDarkTheme()
    val dark = when (mode) {
        QuietThemeMode.LIGHT -> false
        QuietThemeMode.DARK -> true
        QuietThemeMode.SYSTEM -> systemDark
    }
    LaunchedEffect(dark) {
        val transparent = android.graphics.Color.TRANSPARENT
        activity.enableEdgeToEdge(
            statusBarStyle = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent),
            navigationBarStyle = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent),
        )
    }
    QuietInboxTheme(
        mode = mode,
        dynamicColor = s?.dynamicColor ?: false,
        reduceMotion = s?.reduceMotion ?: false,
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val unlock = { viewModel.lock.prompt(activity, activity.getString(R.string.lock_prompt_title)) }
            when {
                s == null -> LoadingScreen()
                !s.onboardingCompleted -> BehindLock(locked, unlock) { OnboardingScreen(onFinished = {}) }
                else -> {
                    // Above the lock: it takes every page off the screen, but not the place the user was at.
                    val pages = rememberPages()
                    BehindLock(locked, unlock) {
                        val export by viewModel.export.collectAsStateWithLifecycle()
                        val backup by viewModel.backup.collectAsStateWithLifecycle()
                        MainNavigation(pages, export, viewModel::exportResultShown, backup, viewModel::backupResultShown)
                    }
                }
            }
        }
    }
}

/** Composes [content] only while the app is open: what is locked is not in the view tree at all. */
@Composable
internal fun BehindLock(locked: Boolean?, onUnlock: () -> Unit, content: @Composable () -> Unit) = when (locked) {
    null -> LoadingScreen()
    true -> LockScreen(onUnlock)
    false -> content()
}

@Composable
private fun LockScreen(onUnlock: () -> Unit) {
    LaunchedEffect(Unit) { onUnlock() }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(32.dp)) {
            Box(
                Modifier.size(120.dp).clip(MaterialShapes.Clover4Leaf.toShape()).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Lock, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(48.dp)) }
            Text(stringResource(R.string.lock_title), style = MaterialTheme.typography.headlineSmall)
            Button(onClick = onUnlock) { Text(stringResource(R.string.lock_button)) }
        }
    }
}
