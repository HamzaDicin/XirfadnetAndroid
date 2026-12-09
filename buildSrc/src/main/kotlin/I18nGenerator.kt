import groovy.json.JsonSlurper
import java.io.File

/**
 * Converts the website's i18next JSON files (plus the app-only JSON files) into Android
 * string and plural resources, and a typed Kotlin accessor for every string that has
 * placeholders. Fails on a key that is missing in a language or on placeholders that
 * differ between languages, so the three languages can never drift apart.
 */
@Suppress("TooManyFunctions")
object I18nGenerator {
    val LANGUAGES = listOf("fr", "en", "ar")
    private val PLURAL_SUFFIX = Regex("_(zero|one|two|few|many|other)$")
    private val PLACEHOLDER = Regex("""\{\{\s*([A-Za-z0-9_]+)\s*\}\}""")
    private val KOTLIN_KEYWORDS = setOf("as", "in", "is", "do", "if", "for", "fun", "val", "var", "when", "object", "class")

    class Entry(val name: String, val forms: Map<String, String>) {
        val isPlural get() = forms.keys.any { it.isNotEmpty() }
    }

    fun flatten(node: Any?, prefix: String = "", out: MutableMap<String, String> = linkedMapOf()): Map<String, String> {
        @Suppress("UNCHECKED_CAST")
        val map = node as Map<String, Any?>
        for ((k, v) in map) {
            val key = if (prefix.isEmpty()) k else "$prefix.$k"
            when (v) {
                is Map<*, *> -> flatten(v, key, out)
                is String -> out[key] = v
                else -> error("i18n: $key is not a string")
            }
        }
        return out
    }

    /** Groups "a.b_one", "a.b_other" into one plural entry named "a_b". */
    fun group(flat: Map<String, String>): Map<String, Entry> {
        val forms = linkedMapOf<String, MutableMap<String, String>>()
        val pluralBases = flat.keys.filter { PLURAL_SUFFIX.containsMatchIn(it) }.map { it.replace(PLURAL_SUFFIX, "") }.toSet()
        for ((key, value) in flat) {
            val m = PLURAL_SUFFIX.find(key)
            val base = if (m != null && key.replace(PLURAL_SUFFIX, "") in pluralBases) key.replace(PLURAL_SUFFIX, "") else key
            val quantity = if (base != key) m!!.groupValues[1] else ""
            require(base !in pluralBases || quantity.isNotEmpty()) { "i18n: $key is both a string and a plural" }
            forms.getOrPut(resName(base)) { linkedMapOf() }[quantity] = value
        }
        return forms.mapValues { (name, f) -> Entry(name, f) }
    }

    fun resName(key: String) = key.replace('.', '_').replace('-', '_')

    fun placeholders(entry: Entry): List<String> =
        entry.forms.values.flatMap { v -> PLACEHOLDER.findAll(v).map { it.groupValues[1] } }.distinct().sorted()

    /** Returns the list of problems; empty when the languages agree. */
    fun check(byLang: Map<String, Map<String, Entry>>): List<String> {
        val problems = mutableListOf<String>()
        val all = byLang.values.flatMap { it.keys }.toSortedSet()
        for (name in all) {
            val present = byLang.filterValues { name in it }
            for (lang in byLang.keys - present.keys) problems += "[$lang] missing key $name"
            if (present.size < 2) continue
            val kinds = present.mapValues { it.value.getValue(name).isPlural }
            if (kinds.values.toSet().size > 1) problems += "$name is a plural in some languages only: $kinds"
            present.forEach { (lang, entries) ->
                val e = entries.getValue(name)
                if (e.isPlural && "other" !in e.forms) problems += "[$lang] plural $name has no 'other' form"
            }
            val sets = present.mapValues { placeholders(it.value.getValue(name)).toSet() - "count" }
            if (sets.values.toSet().size > 1) problems += "$name has different placeholders: $sets"
        }
        return problems
    }

    fun escape(raw: String, formatted: Boolean, args: List<String>): String {
        var s = raw
            .replace("\\", "\\\\")
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("'", "\\'")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\t", "\\t")
        if (formatted) {
            s = s.replace("%", "%%")
            s = PLACEHOLDER.replace(s) { m -> "%${args.indexOf(m.groupValues[1]) + 1}\$s" }
        }
        if (s.startsWith("@") || s.startsWith("?")) s = "\\" + s
        if (s != s.trim() || s.contains("  ")) s = "\"$s\""
        return s
    }

    fun xml(entries: Map<String, Entry>, argsOf: Map<String, List<String>>): String = buildString {
        appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
        appendLine("""<!-- Generated from i18n/web and i18n/app by the generateI18n task. Do not edit. -->""")
        val ignored = "UnusedResources,TypographyEllipsis,TypographyDashes,PluralsCandidate,Typos,ImpliedQuantity,MissingQuantity,UnusedQuantity"
        appendLine("""<resources xmlns:tools="http://schemas.android.com/tools" tools:ignore="$ignored">""")
        for ((name, e) in entries.toSortedMap()) {
            val args = argsOf.getValue(name)
            val formatted = args.isNotEmpty()
            if (e.isPlural) {
                appendLine("""    <plurals name="$name">""")
                for (q in listOf("zero", "one", "two", "few", "many", "other")) {
                    val v = e.forms[q] ?: continue
                    appendLine("""        <item quantity="$q">${escape(v, true, args)}</item>""")
                }
                appendLine("    </plurals>")
            } else {
                val v = e.forms.getValue("")
                val attr = if (!formatted && v.contains('%')) """ formatted="false"""" else ""
                appendLine("""    <string name="$name"$attr>${escape(v, formatted, args)}</string>""")
            }
        }
        appendLine("</resources>")
    }

    fun kotlin(pkg: String, entries: Map<String, Entry>, argsOf: Map<String, List<String>>): String = buildString {
        appendLine("// Generated by the generateI18n task. Do not edit.")
        appendLine("package $pkg")
        appendLine()
        appendLine("import com.xirfadnet.app.R")
        appendLine("import com.xirfadnet.app.core.ui.UiText")
        appendLine()
        appendLine("/** Typed accessors for every translated text that takes values; arguments are named as in the website. */")
        appendLine("@Suppress(\"FunctionName\", \"FunctionNaming\", \"TooManyFunctions\", \"LargeClass\", \"LongParameterList\")")
        appendLine("object Txt {")
        for ((name, e) in entries.toSortedMap()) {
            val args = argsOf.getValue(name)
            if (!e.isPlural && args.isEmpty()) continue
            val params = args.filter { !(e.isPlural && it == "count") }.map { param(it) }
            if (e.isPlural) {
                val sig = (listOf("count: Int") + params.map { "$it: Any" }).joinToString(", ")
                val values = args.joinToString(", ") { if (it == "count") "count" else param(it) }
                appendLine("    fun $name($sig): UiText = UiText.Plural(R.plurals.$name, count, listOf($values))")
            } else {
                val sig = params.joinToString(", ") { "$it: Any" }
                val values = args.joinToString(", ") { param(it) }
                appendLine("    fun $name($sig): UiText = UiText.Res(R.string.$name, listOf($values))")
            }
        }
        appendLine("}")
    }

    private fun param(name: String) = if (name in KOTLIN_KEYWORDS) "`$name`" else name

    fun load(dir: File, lang: String): Map<String, String> {
        val f = File(dir, "$lang.json")
        if (!f.exists()) return emptyMap()
        return flatten(JsonSlurper().parse(f))
    }

    fun generate(webDir: File, appDir: File, resOut: File, srcOut: File, pkg: String) {
        val byLang = LANGUAGES.associateWith { lang ->
            val web = load(webDir, lang)
            val app = load(appDir, lang)
            val clash = web.keys.intersect(app.keys)
            require(clash.isEmpty()) { "i18n: app keys also defined by the website: $clash" }
            val names = (web + app).keys.groupBy { resName(it.replace(PLURAL_SUFFIX, "")) }
            names.filterValues { keys -> keys.map { it.replace(PLURAL_SUFFIX, "") }.toSet().size > 1 }
                .forEach { (n, keys) -> error("i18n: keys $keys collide as resource name $n") }
            group(web + app)
        }
        val problems = check(byLang)
        if (problems.isNotEmpty()) error("i18n check failed:\n" + problems.joinToString("\n"))

        val names = byLang.values.flatMap { it.keys }.toSet()
        val argsOf = names.associateWith { n -> byLang.values.flatMap { placeholders(it.getValue(n)) }.distinct().sorted() }
        resOut.deleteRecursively()
        for (lang in LANGUAGES) {
            val dir = File(resOut, if (lang == "fr") "values" else "values-$lang")
            dir.mkdirs()
            File(dir, "strings_i18n.xml").writeText(xml(byLang.getValue(lang), argsOf))
        }
        srcOut.deleteRecursively()
        val pkgDir = File(srcOut, pkg.replace('.', '/')).apply { mkdirs() }
        File(pkgDir, "Txt.kt").writeText(kotlin(pkg, byLang.getValue("fr"), argsOf))
    }
}
