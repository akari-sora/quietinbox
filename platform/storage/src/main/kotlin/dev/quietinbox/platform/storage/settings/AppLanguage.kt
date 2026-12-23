package dev.quietinbox.platform.storage.settings

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.core.content.edit
import java.util.Locale

/**
 * The language the user picked for QuietInbox alone. Android 13 and later keep it themselves (it is
 * the same choice as in the system's per-app language settings); before that it is a preference
 * applied to every context that reads strings.
 *
 * It is read while an activity is being attached, before anything asynchronous can answer, so it
 * lives in SharedPreferences rather than the settings DataStore. "Delete all data" leaves it alone:
 * the welcome pages that follow should stay readable.
 */
object AppLanguage {
    /** [name] is the language's own name, and is never translated. */
    data class Choice(val tag: String, val name: String)

    /** Must list the same languages as `locales_config.xml` and the catalogues; `tools/check-strings.py` compares them. */
    val CHOICES: List<Choice> = listOf(
        Choice("en", "English"),
        Choice("id", "Bahasa Indonesia"),
        Choice("de", "Deutsch"),
        Choice("es", "Español"),
        Choice("fr", "Français"),
        Choice("pt-BR", "Português (Brasil)"),
        Choice("vi", "Tiếng Việt"),
        Choice("ru", "Русский"),
        Choice("ar", "العربية"),
        Choice("hi", "हिन्दी"),
        Choice("th", "ไทย"),
        Choice("zh-Hant", "繁體中文"),
        Choice("zh-Hans", "简体中文"),
        Choice("ja", "日本語"),
        Choice("ko", "한국어"),
    )

    /** The chosen language, or null when QuietInbox follows the device. */
    fun current(context: Context): Choice? {
        val tag = if (Build.VERSION.SDK_INT >= 33) {
            context.getSystemService(LocaleManager::class.java).applicationLocales.takeUnless { it.isEmpty }?.get(0)?.toLanguageTag()
        } else {
            stored(context)
        }
        return tag?.let(::match)
    }

    /** Applies [choice] (null: follow the device) and shows [activity] in it. */
    fun choose(activity: Activity, choice: Choice?) {
        if (Build.VERSION.SDK_INT >= 33) {
            activity.getSystemService(LocaleManager::class.java).applicationLocales =
                if (choice == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(choice.tag)
        } else {
            preferences(activity).edit(commit = true) { if (choice == null) remove(KEY) else putString(KEY, choice.tag) }
            activity.recreate()
        }
    }

    /** Configuration for `Activity.applyOverrideConfiguration`, or null when there is nothing to override. */
    fun overrideFor(base: Context): Configuration? {
        if (Build.VERSION.SDK_INT >= 33) return null
        val choice = stored(base)?.let(::match) ?: return null
        return Configuration().apply {
            fontScale = 0f // 0 means "not set": the user's font size stays
            setLocale(Locale.forLanguageTag(choice.tag))
        }
    }

    /**
     * [context] with its strings in the chosen language. For notifications and files, which are
     * written from the application context: it was created before the language was changed.
     */
    fun localized(context: Context): Context = overrideFor(context)?.let(context::createConfigurationContext) ?: context

    /** An update to Android 13 moves the choice to where the system now keeps it. */
    fun moveToSystem(context: Context) {
        if (Build.VERSION.SDK_INT < 33) return
        val choice = stored(context)?.let(::match) ?: return
        val manager = context.getSystemService(LocaleManager::class.java)
        if (manager.applicationLocales.isEmpty) manager.applicationLocales = LocaleList.forLanguageTags(choice.tag)
        preferences(context).edit { remove(KEY) }
    }

    /**
     * The offered language for a tag Android hands back, which may carry a region or leave the
     * script out: zh-TW and zh-Hant-HK are both 繁體中文, id-ID is Bahasa Indonesia.
     */
    fun match(tag: String): Choice? {
        val locale = Locale.forLanguageTag(tag)
        // Java kept the pre-1989 codes for a long time; "in" is Indonesian.
        val language = if (locale.language == "in") "id" else locale.language
        if (language == "zh") {
            val traditional = locale.script == "Hant" || (locale.script.isEmpty() && locale.country in setOf("TW", "HK", "MO"))
            return CHOICES.first { it.tag == if (traditional) "zh-Hant" else "zh-Hans" }
        }
        return CHOICES.firstOrNull { it.tag.substringBefore('-') == language }
    }

    private fun stored(context: Context): String? = preferences(context).getString(KEY, null)

    private fun preferences(context: Context) = context.getSharedPreferences("quietinbox_language", Context.MODE_PRIVATE)

    private const val KEY = "tag"
}
