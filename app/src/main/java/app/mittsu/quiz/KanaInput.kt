package app.mittsu.quiz

/**
 * Romaji-to-kana conversion for typed reading answers, so no Japanese keyboard is needed.
 *
 * Works like the input on WaniKani: lowercase romaji becomes hiragana, UPPERCASE becomes
 * katakana, and kana typed on a real Japanese keyboard passes straight through.
 * While typing ([final] false) an unfinished syllable such as "k" or "ky" stays as romaji;
 * a lone trailing "n" is only turned into ん when the answer is submitted ([final] true).
 */
object KanaInput {

    fun convert(input: String, final: Boolean = false): String {
        val out = StringBuilder()
        var i = 0
        while (i < input.length) {
            val c = input[i]
            if (!c.isAsciiLetter() && c != '-') {
                out.append(c); i++; continue
            }
            if (c == '-') { out.append('ー'); i++; continue }
            val katakana = c.isUpperCase()
            val rest = input.substring(i).lowercase()

            // Double consonant: "kk" → っk (but "nn" is ん).
            if (rest.length >= 2 && rest[0] == rest[1] && rest[0] in DOUBLING) {
                out.append(kana("っ", katakana)); i++; continue
            }
            // "n": ん before a consonant, or as "nn" / "n'".
            if (rest[0] == 'n') {
                if (rest.startsWith("nn")) { out.append(kana("ん", katakana)); i += 2; continue }
                if (rest.startsWith("n'")) { out.append(kana("ん", katakana)); i += 2; continue }
                if (rest.length >= 2 && rest[1] !in VOWELS && rest[1] != 'y' && rest[1].isAsciiLetter()) {
                    out.append(kana("ん", katakana)); i++; continue
                }
                if (rest.length == 1) {
                    if (final) out.append(kana("ん", katakana)) else out.append(c)
                    i++; continue
                }
            }
            val match = (MAX_KEY downTo 1).firstNotNullOfOrNull { len ->
                if (rest.length >= len) TABLE[rest.substring(0, len)]?.let { len to it } else null
            }
            if (match != null) {
                out.append(kana(match.second, katakana)); i += match.first; continue
            }
            // Could still become a syllable: leave it as typed for now.
            if (!final && TABLE.keys.any { it.length > rest.length && it.startsWith(rest) }) {
                out.append(input.substring(i)); break
            }
            out.append(c); i++
        }
        return out.toString()
    }

    /** True when the text still contains romaji letters after conversion. */
    fun hasLatin(text: String): Boolean = text.any { it.isAsciiLetter() }

    private fun Char.isAsciiLetter() = this in 'a'..'z' || this in 'A'..'Z'

    private fun kana(hiragana: String, katakana: Boolean): String =
        if (!katakana) hiragana else buildString { for (ch in hiragana) append(if (ch in 'ぁ'..'ゖ') ch + 0x60 else ch) }

    private const val VOWELS = "aeiou"
    private const val DOUBLING = "bcdfghjklmpqrstvwxyz"

    private val TABLE: Map<String, String> = buildMap {
        val vowels = listOf("a", "i", "u", "e", "o")
        fun row(prefix: String, kana: String) = vowels.forEachIndexed { idx, v ->
            val k = kana.getOrNull(idx)?.toString() ?: return@forEachIndexed
            if (k != "_") put(prefix + v, k)
        }
        row("", "あいうえお")
        row("k", "かきくけこ"); row("g", "がぎぐげご")
        row("s", "さしすせそ"); row("z", "ざじずぜぞ")
        row("t", "たちつてと"); row("d", "だぢづでど")
        row("n", "なにぬねの"); row("h", "はひふへほ")
        row("b", "ばびぶべぼ"); row("p", "ぱぴぷぺぽ")
        row("m", "まみむめも"); row("r", "らりるれろ")
        row("l", "らりるれろ")
        put("ya", "や"); put("yu", "ゆ"); put("yo", "よ"); put("ye", "いぇ")
        put("wa", "わ"); put("wo", "を"); put("wi", "うぃ"); put("we", "うぇ")
        put("shi", "し"); put("chi", "ち"); put("tsu", "つ"); put("fu", "ふ"); put("ji", "じ")
        put("si", "し"); put("ti", "ち"); put("tu", "つ"); put("hu", "ふ"); put("zi", "じ")
        put("di", "ぢ"); put("du", "づ")
        put("fa", "ふぁ"); put("fi", "ふぃ"); put("fe", "ふぇ"); put("fo", "ふぉ")
        put("va", "ゔぁ"); put("vi", "ゔぃ"); put("vu", "ゔ"); put("ve", "ゔぇ"); put("vo", "ゔぉ")
        put("je", "じぇ"); put("che", "ちぇ"); put("she", "しぇ")
        put("thi", "てぃ"); put("dhi", "でぃ"); put("tsa", "つぁ")
        // Yōon: kya, sha, cha, ja, ...
        val small = mapOf("a" to "ゃ", "u" to "ゅ", "o" to "ょ")
        val yRows = mapOf("k" to "き", "g" to "ぎ", "s" to "し", "z" to "じ", "t" to "ち", "d" to "ぢ",
            "n" to "に", "h" to "ひ", "b" to "び", "p" to "ぴ", "m" to "み", "r" to "り", "l" to "り", "c" to "ち", "j" to "じ")
        for ((p, base) in yRows) for ((v, s) in small) put("${p}y$v", base + s)
        for ((v, s) in small) {
            put("sh$v", "し$s"); put("ch$v", "ち$s"); put("j$v", "じ$s")
        }
        // Small kana: xa, la-style via x prefix, xtsu, xya.
        row("x", "ぁぃぅぇぉ")
        put("xtsu", "っ"); put("xtu", "っ"); put("ltsu", "っ"); put("ltu", "っ")
        put("xya", "ゃ"); put("xyu", "ゅ"); put("xyo", "ょ"); put("xwa", "ゎ")
        put("xka", "ゕ"); put("xke", "ゖ")
    }
    private val MAX_KEY = TABLE.keys.maxOf { it.length }
}
