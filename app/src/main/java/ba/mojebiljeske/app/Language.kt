package ba.mojebiljeske.app

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.core.content.edit
import java.util.Locale

/**
 * Language of the app. Empty tag means the same as the phone.
 * Since Android 13 the system remembers it (and offers it in its own settings), before that the app does.
 */
object Language {
    val tags = listOf("", "en", "bs")

    private fun file(context: Context) = context.getSharedPreferences("language", Context.MODE_PRIVATE)

    fun current(context: Context): String =
        if (Build.VERSION.SDK_INT >= 33) {
            val list = context.getSystemService(LocaleManager::class.java).applicationLocales
            if (list.isEmpty) "" else list[0].language
        } else file(context).getString("tag", "")!!

    fun choose(activity: Activity, tag: String) {
        if (tag == current(activity)) return
        if (Build.VERSION.SDK_INT >= 33) {
            activity.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
        } else {
            file(activity).edit(commit = true) { putString("tag", tag) }
            activity.recreate()
        }
    }

    /** The language the app has to set by itself, or null if the system takes care of it. */
    fun override(context: Context): Locale? {
        if (Build.VERSION.SDK_INT >= 33) return null
        val tag = current(context)
        val locale = if (tag.isEmpty()) Resources.getSystem().configuration.locales[0] else Locale.forLanguageTag(tag)
        Locale.setDefault(locale) // for dates and sorting
        return locale.takeIf { tag.isNotEmpty() }
    }
}
