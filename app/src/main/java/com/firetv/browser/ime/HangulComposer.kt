package com.firetv.browser.ime

/**
 * Standard Korean 2-beolsik (두벌식) Hangul composition automata.
 *
 * Handles:
 * - Choseong + Jungseong + Jongseong syllable composition (U+AC00..U+D7A3)
 * - Compound vowels (ㅘ, ㅙ, ㅚ, ㅝ, ㅞ, ㅟ, ㅢ)
 * - Compound final consonants / 겹받침 (ㄳ, ㄵ, ㄶ, ㄺ, ㄻ, ㄼ, ㄽ, ㄾ, ㄿ, ㅀ, ㅄ)
 * - Jongseong splitting when a vowel follows (도깨비불 현상: 한+ㅏ -> 하나, 닭+ㅏ -> 달가)
 * - Consonants that cannot be jongseong (ㄸ, ㅃ, ㅉ)
 * - Jamo-level backspace decomposition while composing
 */
class HangulComposer {

    private val committed = StringBuilder()

    private var cho: Int = -1
    private var jung: Int = -1
    private var jong: Int = 0

    fun setText(initial: String) {
        committed.clear()
        committed.append(initial)
        resetComposing()
    }

    fun getText(): String {
        val composing = currentComposingChar()
        return if (composing != null) {
            committed.toString() + composing
        } else {
            committed.toString()
        }
    }

    fun getCommittedText(): String = committed.toString()

    fun getComposingChar(): Char? = currentComposingChar()

    fun isComposing(): Boolean = cho != -1 || jung != -1

    fun commit() {
        currentComposingChar()?.let { committed.append(it) }
        resetComposing()
    }

    fun clear() {
        committed.clear()
        resetComposing()
    }

    fun inputLiteral(text: String) {
        if (text.isEmpty()) return
        commit()
        committed.append(text)
    }

    fun inputJamo(jamo: Char) {
        val choIdx = CHO_MAP[jamo]
        if (choIdx != null) {
            inputConsonant(jamo, choIdx)
            return
        }
        val jungIdx = JUNG_MAP[jamo]
        if (jungIdx != null) {
            inputVowel(jamo, jungIdx)
            return
        }
        inputLiteral(jamo.toString())
    }

    fun backspace() {
        when {
            jong != 0 -> {
                val split = SPLIT_JONG[jong]
                jong = split?.first ?: 0
            }
            jung != -1 -> {
                val split = SPLIT_JUNG[jung]
                jung = split?.first ?: -1
            }
            cho != -1 -> {
                cho = -1
            }
            committed.isNotEmpty() -> {
                committed.deleteCharAt(committed.length - 1)
            }
        }
    }

    private fun inputConsonant(jamo: Char, choIdx: Int) {
        when {
            // Empty state: start with choseong
            cho == -1 && jung == -1 -> {
                cho = choIdx
            }
            // Standalone vowel was composing: commit it, then start consonant
            cho == -1 && jung != -1 -> {
                commit()
                cho = choIdx
            }
            // Choseong only (no vowel yet): commit standalone consonant, start new consonant
            cho != -1 && jung == -1 -> {
                commit()
                cho = choIdx
            }
            // Choseong + Jungseong (no jongseong yet)
            cho != -1 && jung != -1 && jong == 0 -> {
                val jongIdx = JONG_MAP[jamo]
                if (jongIdx != null) {
                    jong = jongIdx
                } else {
                    // ㄸ, ㅃ, ㅉ cannot be jongseong
                    commit()
                    cho = choIdx
                }
            }
            // Already has jongseong: try compound jongseong (겹받침)
            else -> {
                val combined = COMPOUND_JONG[Pair(jong, jamo)]
                if (combined != null) {
                    jong = combined
                } else {
                    commit()
                    cho = choIdx
                }
            }
        }
    }

    private fun inputVowel(jamo: Char, jungIdx: Int) {
        when {
            // Empty state: standalone vowel
            cho == -1 && jung == -1 -> {
                jung = jungIdx
            }
            // Standalone vowel: try compound vowel
            cho == -1 && jung != -1 -> {
                val combined = COMPOUND_JUNG[Pair(jung, jamo)]
                if (combined != null) {
                    jung = combined
                } else {
                    commit()
                    jung = jungIdx
                }
            }
            // Choseong only: combine into CV syllable
            cho != -1 && jung == -1 -> {
                jung = jungIdx
            }
            // Choseong + Jungseong (no jongseong): try compound vowel
            cho != -1 && jung != -1 && jong == 0 -> {
                val combined = COMPOUND_JUNG[Pair(jung, jamo)]
                if (combined != null) {
                    jung = combined
                } else {
                    commit()
                    jung = jungIdx
                }
            }
            // Choseong + Jungseong + Jongseong: split jongseong to next syllable's choseong
            else -> {
                val split = SPLIT_JONG[jong]
                if (split != null) {
                    val (remainJong, movedConsonant) = split
                    jong = remainJong
                    commit()
                    cho = CHO_MAP[movedConsonant] ?: -1
                    jung = jungIdx
                } else {
                    val movedConsonant = JONG_LIST[jong]
                    jong = 0
                    commit()
                    cho = CHO_MAP[movedConsonant] ?: -1
                    jung = jungIdx
                }
            }
        }
    }

    private fun currentComposingChar(): Char? {
        return when {
            cho != -1 && jung != -1 -> {
                (0xAC00 + (cho * 21 + jung) * 28 + jong).toChar()
            }
            cho != -1 -> CHO_LIST[cho]
            jung != -1 -> JUNG_LIST[jung]
            else -> null
        }
    }

    private fun resetComposing() {
        cho = -1
        jung = -1
        jong = 0
    }

    companion object {
        private val CHO_LIST = charArrayOf(
            'ㄱ', 'ㄲ', 'ㄴ', 'ㄷ', 'ㄸ', 'ㄹ', 'ㅁ', 'ㅂ', 'ㅃ',
            'ㅅ', 'ㅆ', 'ㅇ', 'ㅈ', 'ㅉ', 'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ'
        )

        private val JUNG_LIST = charArrayOf(
            'ㅏ', 'ㅐ', 'ㅑ', 'ㅒ', 'ㅓ', 'ㅔ', 'ㅕ', 'ㅖ', 'ㅗ', 'ㅘ', 'ㅙ',
            'ㅚ', 'ㅛ', 'ㅜ', 'ㅝ', 'ㅞ', 'ㅟ', 'ㅠ', 'ㅡ', 'ㅢ', 'ㅣ'
        )

        private val JONG_LIST = charArrayOf(
            '\u0000', 'ㄱ', 'ㄲ', 'ㄳ', 'ㄴ', 'ㄵ', 'ㄶ', 'ㄷ', 'ㄹ', 'ㄺ', 'ㄻ',
            'ㄼ', 'ㄽ', 'ㄾ', 'ㄿ', 'ㅀ', 'ㅁ', 'ㅂ', 'ㅄ', 'ㅅ', 'ㅆ', 'ㅇ',
            'ㅈ', 'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ'
        )

        private val CHO_MAP: Map<Char, Int> = CHO_LIST.withIndex().associate { it.value to it.index }
        private val JUNG_MAP: Map<Char, Int> = JUNG_LIST.withIndex().associate { it.value to it.index }
        private val JONG_MAP: Map<Char, Int> = JONG_LIST.withIndex()
            .filter { it.index > 0 }
            .associate { it.value to it.index }

        // Compound jungseong: (firstJungIdx, secondVowelChar) -> combinedJungIdx
        private val COMPOUND_JUNG: Map<Pair<Int, Char>, Int> = mapOf(
            Pair(8, 'ㅏ') to 9,   // ㅗ + ㅏ = ㅘ
            Pair(8, 'ㅐ') to 10,  // ㅗ + ㅐ = ㅙ
            Pair(8, 'ㅣ') to 11,  // ㅗ + ㅣ = ㅚ
            Pair(13, 'ㅓ') to 14, // ㅜ + ㅓ = ㅝ
            Pair(13, 'ㅔ') to 15, // ㅜ + ㅔ = ㅞ
            Pair(13, 'ㅣ') to 16, // ㅜ + ㅣ = ㅟ
            Pair(18, 'ㅣ') to 19  // ㅡ + ㅣ = ㅢ
        )

        // Reverse map for backspace decomposition of compound jungseong
        private val SPLIT_JUNG: Map<Int, Pair<Int, Char>> =
            COMPOUND_JUNG.entries.associate { (k, v) -> v to k }

        // Compound jongseong: (firstJongIdx, secondConsonantChar) -> combinedJongIdx
        private val COMPOUND_JONG: Map<Pair<Int, Char>, Int> = mapOf(
            Pair(1, 'ㅅ') to 3,   // ㄱ + ㅅ = ㄳ
            Pair(4, 'ㅈ') to 5,   // ㄴ + ㅈ = ㄵ
            Pair(4, 'ㅎ') to 6,   // ㄴ + ㅎ = ㄶ
            Pair(8, 'ㄱ') to 9,   // ㄹ + ㄱ = ㄺ
            Pair(8, 'ㅁ') to 10,  // ㄹ + ㅁ = ㄻ
            Pair(8, 'ㅂ') to 11,  // ㄹ + ㅂ = ㄼ
            Pair(8, 'ㅅ') to 12,  // ㄹ + ㅅ = ㄽ
            Pair(8, 'ㅌ') to 13,  // ㄹ + ㅌ = ㄾ
            Pair(8, 'ㅍ') to 14,  // ㄹ + ㅍ = ㄿ
            Pair(8, 'ㅎ') to 15,  // ㄹ + ㅎ = ㅀ
            Pair(17, 'ㅅ') to 18  // ㅂ + ㅅ = ㅄ
        )

        // Reverse map for jongseong splitting & backspace decomposition
        private val SPLIT_JONG: Map<Int, Pair<Int, Char>> =
            COMPOUND_JONG.entries.associate { (k, v) -> v to k }
    }
}
