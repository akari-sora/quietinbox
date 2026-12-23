package dev.quietinbox.core.designsystem.components

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import dev.quietinbox.core.designsystem.theme.AvatarPalette
import dev.quietinbox.core.designsystem.theme.AvatarPaletteDark
import dev.quietinbox.core.designsystem.theme.LocalQuietDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Monogram avatar with a stable colour derived from [key]; never shows a source photo.
 *
 * The name always stands next to it, so a screen reader skips the picture: its letters ("QT") say
 * nothing, and the name would be read twice. [description] is for the one place where it is the
 * only sign of what it stands for.
 */
@Composable
fun MonogramAvatar(
    label: String?,
    key: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    description: String? = null,
) {
    val palette = if (LocalQuietDark.current) AvatarPaletteDark else AvatarPalette
    val (bg, fg) = palette[(key.hashCode() and 0x7fffffff) % palette.size]
    val initials = monogram(label)
    // The circle does not grow with the font setting, so its letters must not either.
    val letters = with(LocalDensity.current) { (size * 0.38f).toSp() }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .clearAndSetSemantics { if (description != null) contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            color = fg,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = letters, lineHeight = letters),
            maxLines = 1,
            softWrap = false,
        )
    }
}

private val SINGLE_GLYPH_SCRIPTS = setOf(Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA, Character.UnicodeScript.HANGUL)

fun monogram(label: String?): String {
    val t = label?.trim().orEmpty()
    if (t.isEmpty()) return "?"
    val first = t.codePointAt(0)
    val firstStr = String(Character.toChars(first))
    // One glyph for CJK scripts (a kana or hangul name reads like a Han one), two Latin letters otherwise.
    if (Character.isIdeographic(first) || Character.UnicodeScript.of(first) in SINGLE_GLYPH_SCRIPTS) return firstStr
    // Thai writes some vowels in front of the consonant they follow (ใจดี), and a vowel is not an initial.
    if (Character.UnicodeScript.of(first) == Character.UnicodeScript.THAI) {
        return t.firstOrNull { it in '\u0E01'..'\u0E2E' }?.toString() ?: firstStr
    }
    val parts = t.split(' ', '　').filter { it.isNotBlank() }
    return if (parts.size >= 2) {
        (parts[0].firstCodePoints(1) + parts[1].firstCodePoints(1)).uppercase()
    } else {
        // प्रिया starts with a joined pair of consonants; half of it is a letter with a joiner left over.
        t.firstCodePoints(2).trimEnd('\u094D').uppercase()
    }
}

/**
 * The first [n] code points, never half of one: `take` counts UTF-16 units, so a label that starts
 * with an emoji ("😀 Mom") would otherwise yield a lone surrogate and render as tofu.
 */
private fun String.firstCodePoints(n: Int): String {
    val out = StringBuilder()
    var i = 0
    var taken = 0
    while (i < length && taken < n) {
        val cp = codePointAt(i)
        out.appendCodePoint(cp)
        i += Character.charCount(cp)
        taken++
    }
    return out.toString()
}

/** Loads a launcher icon for [packageName] off the main thread, memoised per composition. */
@Composable
fun rememberAppIcon(packageName: String, sizePx: Int = 96): ImageBitmap? {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(initialValue = null, key1 = packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(packageName)
                drawable.toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).asImageBitmap()
            }.getOrNull()
        }
    }
    return icon
}

@Composable
fun rememberAppLabel(packageName: String): String {
    val context = LocalContext.current
    val label by produceState(initialValue = packageName, key1 = packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.packageManager
                pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
            }.getOrDefault(packageName.substringAfterLast('.'))
        }
    }
    return label
}

/**
 * Small source badge: the app icon clipped to a circle, or a fallback monogram. Pass [label] when
 * the caller knows the source's name: an app that is not installed has no label to look up, and
 * its package's last segment ("android", "orca") makes a misleading monogram.
 *
 * [named] is true where the app's name is written next to the badge: a screen reader then skips the
 * picture instead of saying the name twice.
 */
@Composable
fun SourceBadge(packageName: String, modifier: Modifier = Modifier, size: Dp = 20.dp, label: String? = null, named: Boolean = false) {
    val icon = rememberAppIcon(packageName)
    val installedLabel = rememberAppLabel(packageName)
    val name = label ?: installedLabel
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = name.takeUnless { named },
            modifier = modifier.size(size).clip(CircleShape),
        )
    } else {
        MonogramAvatar(label = name, key = packageName, modifier = modifier, size = size, description = name.takeUnless { named })
    }
}

@Suppress("unused")
private fun PackageManager.hasPackage(name: String): Boolean = runCatching { getPackageInfo(name, 0) }.isSuccess

@Suppress("unused")
private fun Canvas.noop() = Unit
