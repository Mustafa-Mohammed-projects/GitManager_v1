package com.gitmanager.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString

/** تلوين نحوي خفيف بالتعابير النمطية: Kotlin, Java, Python, JS, TS, JSON, XML, YAML, MD, HTML, CSS. */
object Highlighter {
    private class Lang(val major: Regex, val majorColors: List<Int>, val extra: List<Pair<Regex, Int>>)

    // فهارس الألوان: 0 تعليق، 1 نص، 2 كلمة مفتاحية، 3 رقم، 4 اسم/مفتاح، 5 تمييز
    private const val KT = "fun val var class object interface if else when for while do return import package is in as null true false override private public protected internal data sealed enum companion suspend try catch finally throw this super init constructor by lateinit open abstract typealias const inline"
    private const val JAVA = "class interface public private protected static final void int long double float boolean char byte short new return if else for while do switch case break continue try catch finally throw throws import package extends implements null true false this super abstract enum instanceof func let var const struct fn use pub mod impl trait match self namespace using"
    private const val JS = "function const let var class extends return if else for while do switch case break continue try catch finally throw new import export from default async await null undefined true false this typeof instanceof interface type enum implements of in"
    private const val PY = "def class return if elif else for while import from as try except finally raise with lambda None True False and or not in is pass break continue global yield async await self"
    private const val SH = "if then else fi for do done while case esac function echo export local return in"

    private val NUM = Regex("""\b\d+(?:\.\d+)?\b""")
    private fun kw(words: String) = Regex("""\b(?:${words.trim().replace(Regex("\\s+"), "|")})\b""")

    private val CLIKE = Regex("""(//[^\n]*|/\*[\s\S]*?\*/)|("(?:\\.|[^"\\\n])*"|'(?:\\.|[^'\\\n])*'|`[^`]*`)""")
    private val HASH = Regex("""(#[^\n]*)|("(?:\\.|[^"\\\n])*"|'(?:\\.|[^'\\\n])*')""")
    private val XML = Regex("""(<!--[\s\S]*?-->)|("[^"\n]*"|'[^'\n]*')""")
    private val CSSM = Regex("""(/\*[\s\S]*?\*/)|("[^"\n]*"|'[^'\n]*')""")
    private val JSONM = Regex("""("(?:\\.|[^"\\\n])*")(?=\s*:)|("(?:\\.|[^"\\\n])*")""")
    private val MDM = Regex("""(```[\s\S]*?```)|(`[^`\n]+`)""")

    private val cache = HashMap<String, Lang?>()

    private fun langFor(ext: String): Lang? = cache.getOrPut(ext) {
        when (ext) {
            "kt", "kts", "gradle" -> Lang(CLIKE, listOf(0, 1), listOf(kw(KT) to 2, NUM to 3))
            "java", "c", "cpp", "h", "hpp", "cs", "go", "rs", "swift", "php", "dart" ->
                Lang(CLIKE, listOf(0, 1), listOf(kw(JAVA) to 2, NUM to 3))
            "js", "jsx", "ts", "tsx", "mjs" -> Lang(CLIKE, listOf(0, 1), listOf(kw(JS) to 2, NUM to 3))
            "py", "rb" -> Lang(HASH, listOf(0, 1), listOf(kw(PY) to 2, NUM to 3))
            "sh", "bash" -> Lang(HASH, listOf(0, 1), listOf(kw(SH) to 2, NUM to 3))
            "yml", "yaml", "toml", "properties", "conf", "ini" -> Lang(
                HASH, listOf(0, 1),
                listOf(Regex("""(?m)^\s*-?\s*[\w.\-]+(?=\s*[:=])""") to 4, NUM to 3, kw("true false null yes no") to 2)
            )
            "json" -> Lang(JSONM, listOf(4, 1), listOf(NUM to 3, kw("true false null") to 2))
            "xml", "html", "htm", "svg" -> Lang(
                XML, listOf(0, 1),
                listOf(Regex("""</?[A-Za-z][\w:.\-]*""") to 2, Regex("""[\w:\-]+(?==)""") to 4)
            )
            "css", "scss" -> Lang(
                CSSM, listOf(0, 1),
                listOf(Regex("""[\w\-]+(?=\s*:)""") to 4, Regex("""#[0-9a-fA-F]{3,8}\b""") to 3, NUM to 3)
            )
            "md" -> Lang(
                MDM, listOf(1, 1),
                listOf(Regex("""(?m)^#{1,6}[^\n]*""") to 2, Regex("""\*\*[^*\n]+\*\*""") to 5)
            )
            else -> null
        }
    }

    private fun palette(dark: Boolean): List<Color> =
        if (dark) listOf(0xFF8B949E, 0xFFA5D6A7, 0xFFFF7B72, 0xFF79C0FF, 0xFFD2A8FF, 0xFFFFA657).map { Color(it) }
        else listOf(0xFF6A737D, 0xFF22863A, 0xFFD73A49, 0xFF005CC5, 0xFF6F42C1, 0xFFE36209).map { Color(it) }

    fun highlight(src: String, ext: String, dark: Boolean): AnnotatedString {
        val lang = if (src.length > 80_000) null else langFor(ext.lowercase())
        if (lang == null) return AnnotatedString(src)
        val pal = palette(dark)
        val taken = BooleanArray(src.length)
        return buildAnnotatedString {
            append(src)
            fun mark(s: Int, e: Int, c: Int) {
                for (i in s until e) if (taken[i]) return
                for (i in s until e) taken[i] = true
                addStyle(SpanStyle(color = pal[c]), s, e)
            }
            for (m in lang.major.findAll(src)) {
                val gi = (1..lang.majorColors.size).firstOrNull { m.groups[it] != null } ?: continue
                mark(m.range.first, m.range.last + 1, lang.majorColors[gi - 1])
            }
            for ((re, c) in lang.extra) for (m in re.findAll(src)) mark(m.range.first, m.range.last + 1, c)
        }
    }
}
