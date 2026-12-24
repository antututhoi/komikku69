package eu.kanade.tachiyomi.data.mod69.dict

import java.text.Normalizer

// KMK -->
/**
 * 69 mod, Japanese study: finds the dictionary form of an inflected word (食べられなかった → 食べる).
 * Every rule takes an ending off and says which kind of word is left; rules are repeated until nothing fits.
 */
object Mod69Deinflect {

    /** @param types kinds of word this can be ("v1", "v5", "vk", "vs", "adj-i"); empty = the text as it stands. */
    data class Form(val term: String, val types: Set<String>, val reasons: List<String>)

    private class Rule(val from: String, val to: String, val needs: String?, val gives: String, val reason: String)

    private val rules: Map<Char, List<Rule>> = buildRules().groupBy { it.from.last() }

    private fun buildRules(): List<Rule> {
        val out = mutableListOf<Rule>()

        fun add(from: String, to: String, gives: String, reason: String, needs: String? = null) {
            out += Rule(from, to, needs, gives, reason)
        }

        /** All endings that follow the stem of the polite form (食べ-, 書き-). */
        fun stem(stem: String, to: String, gives: String) {
            listOf("ます", "ません", "ました", "ませんでした", "ましょう", "まして", "ましたら").forEach {
                add(stem + it, to, gives, "polite")
            }
            add(stem + "たい", to, gives, "want to", "adj-i")
            add(stem + "たがる", to, gives, "wants to", "v5")
            add(stem + "そう", to, gives, "looks like")
            add(stem + "すぎる", to, gives, "too much", "v1")
            add(stem + "過ぎる", to, gives, "too much", "v1")
            add(stem + "ながら", to, gives, "while")
            add(stem + "なさい", to, gives, "imperative")
            add(stem + "やがる", to, gives, "rude", "v5")
            if (stem.isNotEmpty()) add(stem, to, gives, "stem")
        }

        /** All endings that follow the stem of the negative form (食べ-, 書か-). */
        fun negative(stem: String, to: String, gives: String) {
            add(stem + "ない", to, gives, "negative", "adj-i")
            listOf("ねえ", "ねぇ", "ねー", "ん", "ぬ", "ず", "ずに", "ねば", "なきゃ", "なくちゃ", "んかった").forEach {
                add(stem + it, to, gives, "negative")
            }
        }

        /** た and て forms; [d] is true for んだ / いだ. */
        fun past(stem: String, d: Boolean, to: String, gives: String) {
            val t = if (d) "だ" else "た"
            val e = if (d) "で" else "て"
            add(stem + t, to, gives, "past")
            add(stem + t + "ら", to, gives, "if / when")
            add(stem + t + "り", to, gives, "such as")
            add(stem + e, to, gives, "て form")
            listOf("いる", "る").forEach { add(stem + e + it, to, gives, "continuing", "v1") }
            add(stem + e + "おる", to, gives, "continuing", "v5")
            add(stem + (if (d) "どる" else "とる"), to, gives, "continuing", "v5")
            add(stem + (if (d) "どく" else "とく"), to, gives, "in advance", "v5")
            add(stem + e + "おく", to, gives, "in advance", "v5")
            add(stem + (if (d) "じゃう" else "ちゃう"), to, gives, "completely", "v5")
            add(stem + (if (d) "じまう" else "ちまう"), to, gives, "completely", "v5")
            add(stem + e + "しまう", to, gives, "completely", "v5")
        }

        // godan verbs: ending, a / i / e / o row, stem before た and whether it becomes だ
        listOf(
            listOf("う", "わ", "い", "え", "お", "っ", ""),
            listOf("く", "か", "き", "け", "こ", "い", ""),
            listOf("ぐ", "が", "ぎ", "げ", "ご", "い", "d"),
            listOf("す", "さ", "し", "せ", "そ", "し", ""),
            listOf("つ", "た", "ち", "て", "と", "っ", ""),
            listOf("ぬ", "な", "に", "ね", "の", "ん", "d"),
            listOf("ぶ", "ば", "び", "べ", "ぼ", "ん", "d"),
            listOf("む", "ま", "み", "め", "も", "ん", "d"),
            listOf("る", "ら", "り", "れ", "ろ", "っ", ""),
        ).forEach { (u, a, i, e, o, t, d) ->
            negative(a, u, "v5")
            stem(i, u, "v5")
            past(t, d == "d", u, "v5")
            add(a + "れる", u, "v5", "passive", "v1")
            add(a + "せる", u, "v5", "causative", "v1")
            if (u != "す") add(a + "される", u, "v5", "made to", "v1")
            add(e + "る", u, "v5", "can", "v1")
            add(e + "ば", u, "v5", "if")
            add(e, u, "v5", "imperative")
            add(o + "う", u, "v5", "let's")
        }
        // 行く and the polite verbs in -aru are irregular
        listOf("行" to "行く", "い" to "いく", "逝" to "逝く").forEach { (stem, to) -> past(stem + "っ", false, to, "v5") }
        listOf("なさ", "くださ", "下さ", "いらっしゃ", "おっしゃ", "仰", "ござ", "御座").forEach { stem ->
            add(stem + "います", stem + "る", "v5", "polite")
            add(stem + "いました", stem + "る", "v5", "polite")
            add(stem + "いません", stem + "る", "v5", "polite")
            add(stem + "い", stem + "る", "v5", "imperative")
        }

        // ichidan verbs
        negative("", "る", "v1")
        stem("", "る", "v1")
        past("", false, "る", "v1")
        add("られる", "る", "v1", "can / passive", "v1")
        add("れる", "る", "v1", "can", "v1")
        add("させる", "る", "v1", "causative", "v1")
        add("れば", "る", "v1", "if")
        add("ろ", "る", "v1", "imperative")
        add("よ", "る", "v1", "imperative")
        add("よう", "る", "v1", "let's")

        // する and 来る
        negative("し", "する", "vs")
        add("せず", "する", "vs", "negative")
        add("せずに", "する", "vs", "negative")
        add("せぬ", "する", "vs", "negative")
        stem("し", "する", "vs")
        past("し", false, "する", "vs")
        add("される", "する", "vs", "passive", "v1")
        add("させる", "する", "vs", "causative", "v1")
        add("できる", "する", "vs", "can", "v1")
        add("すれば", "する", "vs", "if")
        add("しろ", "する", "vs", "imperative")
        add("せよ", "する", "vs", "imperative")
        add("しよう", "する", "vs", "let's")
        listOf(Triple("こ", "き", "くる"), Triple("来", "来", "来る")).forEach { (ko, ki, to) ->
            negative(ko, to, "vk")
            stem(ki, to, "vk")
            past(ki, false, to, "vk")
            add(ko + "られる", to, "vk", "can / passive", "v1")
            add(ko + "れる", to, "vk", "can", "v1")
            add(ko + "させる", to, "vk", "causative", "v1")
            add((if (ko == "来") "来" else "く") + "れば", to, "vk", "if")
            add(ko + "い", to, "vk", "imperative")
            add(ko + "よう", to, "vk", "let's")
        }

        // i-adjectives
        add("かった", "い", "adj-i", "past")
        add("かったら", "い", "adj-i", "if / when")
        add("くない", "い", "adj-i", "negative", "adj-i")
        listOf("くねえ", "くねぇ").forEach { add(it, "い", "adj-i", "negative") }
        add("くて", "い", "adj-i", "て form")
        add("く", "い", "adj-i", "-ly")
        add("ければ", "い", "adj-i", "if")
        add("きゃ", "い", "adj-i", "if")
        add("さ", "い", "adj-i", "-ness")
        add("そう", "い", "adj-i", "looks")
        add("さそう", "い", "adj-i", "looks")
        add("すぎる", "い", "adj-i", "too", "v1")
        add("過ぎる", "い", "adj-i", "too", "v1")
        add("がる", "い", "adj-i", "acts", "v5")
        add("かろう", "い", "adj-i", "probably")
        return out
    }

    fun forms(text: String): List<Form> {
        val out = mutableListOf(Form(text, emptySet(), emptyList()))
        val seen = hashSetOf(text to "")
        var i = 0
        while (i < out.size && out.size < 400) {
            val form = out[i++]
            if (form.reasons.size >= 6) continue
            rules[form.term.lastOrNull() ?: continue].orEmpty().forEach { rule ->
                val fits = form.types.isEmpty() || rule.needs in form.types
                if (!fits || !form.term.endsWith(rule.from)) return@forEach
                val term = form.term.dropLast(rule.from.length) + rule.to
                if (term == rule.to && term.length < 2) return@forEach
                if (seen.add(term to rule.gives)) out += Form(term, setOf(rule.gives), listOf(rule.reason) + form.reasons)
            }
            // the bare stem of an ichidan verb (食べ)
            if (i == 1 && text.length > 1 && seen.add(text + "る" to "v1")) out += Form(text + "る", setOf("v1"), listOf("stem"))
        }
        return out
    }

    /** Can [form] be this dictionary word? [wordTypes] is the word's own list, for example "v5 vs". */
    fun fits(form: Form, wordTypes: String): Boolean = form.types.isEmpty() || wordTypes.split(' ').any { type ->
        type in form.types || (type == "vz" && "v1" in form.types)
    }

    // ---- writing

    /** Full-width letters, half-width kana and the like in one common form, without spaces. */
    fun clean(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFKC).filterNot(Char::isWhitespace)

    fun hiragana(text: String): String = buildString {
        text.forEach { append(if (it in 'ァ'..'ヶ') it - 0x60 else it) }
    }

    fun isJapanese(c: Char) = c in '぀'..'ヿ' || c in '㐀'..'鿿' || c == '々' || c == '〆' || c in 'ｦ'..'ﾟ'

    fun isKana(text: String) = text.isNotEmpty() && text.all { it in '぀'..'ヿ' }

    private val romaji = mapOf(
        "a" to "あ", "i" to "い", "u" to "う", "e" to "え", "o" to "お",
        "ka" to "か", "ki" to "き", "ku" to "く", "ke" to "け", "ko" to "こ",
        "ga" to "が", "gi" to "ぎ", "gu" to "ぐ", "ge" to "げ", "go" to "ご",
        "sa" to "さ", "shi" to "し", "si" to "し", "su" to "す", "se" to "せ", "so" to "そ",
        "za" to "ざ", "ji" to "じ", "zi" to "じ", "zu" to "ず", "ze" to "ぜ", "zo" to "ぞ",
        "ta" to "た", "chi" to "ち", "ti" to "ち", "tsu" to "つ", "tu" to "つ", "te" to "て", "to" to "と",
        "da" to "だ", "di" to "ぢ", "du" to "づ", "de" to "で", "do" to "ど",
        "na" to "な", "ni" to "に", "nu" to "ぬ", "ne" to "ね", "no" to "の",
        "ha" to "は", "hi" to "ひ", "fu" to "ふ", "hu" to "ふ", "he" to "へ", "ho" to "ほ",
        "ba" to "ば", "bi" to "び", "bu" to "ぶ", "be" to "べ", "bo" to "ぼ",
        "pa" to "ぱ", "pi" to "ぴ", "pu" to "ぷ", "pe" to "ぺ", "po" to "ぽ",
        "ma" to "ま", "mi" to "み", "mu" to "む", "me" to "め", "mo" to "も",
        "ya" to "や", "yu" to "ゆ", "yo" to "よ",
        "ra" to "ら", "ri" to "り", "ru" to "る", "re" to "れ", "ro" to "ろ",
        "wa" to "わ", "wo" to "を", "fa" to "ふぁ", "fi" to "ふぃ", "fe" to "ふぇ", "fo" to "ふぉ",
        "sha" to "しゃ", "shu" to "しゅ", "sho" to "しょ", "ja" to "じゃ", "ju" to "じゅ", "jo" to "じょ",
        "cha" to "ちゃ", "chu" to "ちゅ", "cho" to "ちょ", "-" to "ー",
    ) + listOf("k" to "き", "g" to "ぎ", "n" to "に", "h" to "ひ", "b" to "び", "p" to "ぴ", "m" to "み", "r" to "り")
        .flatMap { (c, kana) -> listOf("ya" to "ゃ", "yu" to "ゅ", "yo" to "ょ").map { (v, small) -> (c + v) to (kana + small) } }

    /** "taberu" → たべる, or null when it isn't romaji (then it is an English word). */
    fun fromRomaji(text: String): String? {
        val s = text.lowercase()
        if (s.isEmpty() || s.any { it !in 'a'..'z' && it != '-' && it != '\'' }) return null
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            val next = s.getOrNull(i + 1)
            if (c == '\'') {
                i++
                continue
            }
            if (c == 'n' && (next == null || next !in "aiueoy")) {
                out.append('ん')
                i += if (next == 'n' && s.getOrNull(i + 2)?.let { it in "aiueoy" } != true) 2 else 1
                continue
            }
            if (c == next && c !in "aiueon-") {
                out.append('っ')
                i++
                continue
            }
            if (c == 't' && next == 'c') {
                out.append('っ')
                i++
                continue
            }
            val length = (3 downTo 1).firstOrNull { i + it <= s.length && s.substring(i, i + it) in romaji } ?: return null
            out.append(romaji.getValue(s.substring(i, i + length)))
            i += length
        }
        return out.toString()
    }
}

private operator fun <T> List<T>.component6() = this[5]

private operator fun <T> List<T>.component7() = this[6]
// KMK <--
