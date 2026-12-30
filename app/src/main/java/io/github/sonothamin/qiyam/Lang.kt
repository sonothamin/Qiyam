package io.github.sonothamin.qiyam

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale
import org.json.JSONObject

/**
 * Translations live in assets/lang, one JSON file per language, keyed by the English text.
 * To add a language, copy a file, name it by its language code and set "@name" (and "@rtl",
 * and "@digits" if it has its own numerals).
 * Anything a file lacks is shown in English.
 */
object Lang {
    /** [letter] stands for the script in the picker; a file gives it as "@letter". */
    class Option(val code: String, val name: String, val letter: String)

    private class Table(val code: String, val rtl: Boolean, val text: Map<String, String>,
                        val digits: String? = null)

    // Held as state, so screens redraw when the language changes.
    private var table by mutableStateOf(Table("en", false, emptyMap()))

    val code get() = table.code
    val rtl get() = table.rtl
    val locale: Locale get() = Locale.forLanguageTag(table.code)

    private fun read(ctx: Context, code: String) =
        JSONObject(ctx.assets.open("lang/$code.json").bufferedReader().use { it.readText() })

    fun options(ctx: Context): List<Option> = listOf(Option("en", "English", "A")) +
        ctx.assets.list("lang").orEmpty().filter { it.endsWith(".json") }.sorted()
            .map { it.removeSuffix(".json") }.map { code ->
                val json = read(ctx, code)
                val name = json.getString("@name")
                Option(code, name, json.optString("@letter", name.take(1)))
            }

    /** Applies the saved language; English until one is chosen. */
    fun load(ctx: Context) {
        val wanted = ctx.prefs().getString("lang", null) ?: "en"
        val code = if (ctx.assets.list("lang").orEmpty().contains("$wanted.json")) wanted else "en"
        if (code != table.code) table = if (code == "en") Table("en", false, emptyMap()) else {
            val json = read(ctx, code)
            Table(code, json.optBoolean("@rtl"), json.keys().asSequence().associateWith { json.getString(it) },
                json.optString("@digits").takeIf { it.length == 10 })
        }
        // Month and day names follow the language.
        // English keeps the phone's own regional form where there is one.
        val phone = ctx.resources.configuration.locales[0]
        Locale.setDefault(if (phone.language == code) phone else locale)
    }

    fun use(ctx: Context, code: String) {
        ctx.prefs().edit().putString("lang", code).apply()
        load(ctx)
        Reminders.register(ctx)
        Widgets.refresh(ctx)
    }

    fun text(key: String) = table.text[key] ?: key

    /** [s] with 0 to 9 written in the language's own digits, if its file gives "@digits". */
    fun digits(s: String): String {
        val own = table.digits ?: return s
        return String(CharArray(s.length) { i -> s[i].let { if (it in '0'..'9') own[it - '0'] else it } })
    }
}

/** [key] in the chosen language, with {0}, {1}… replaced by [args]. */
fun tr(key: String, vararg args: Any): String =
    Lang.digits(args.foldIndexed(Lang.text(key)) { i, s, a -> s.replace("{$i}", a.toString()) })
