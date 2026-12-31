package com.firetv.browser.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HangulComposerTest {

    @Test
    fun basicHangulWords_composeAccurately() {
        val c = HangulComposer()
        "ㅎㅏㄴㄱㅡㄹ".forEach { c.inputJamo(it) }
        assertEquals("한글", c.getText())
        assertTrue(c.isComposing())

        c.inputLiteral(" ")
        assertFalse(c.isComposing())
        "ㄱㅓㅁㅅㅐㄱ".forEach { c.inputJamo(it) }
        assertEquals("한글 검색", c.getText())
    }

    @Test
    fun compoundVowels_composeAndDecompose() {
        val c = HangulComposer()
        "ㄱㅗㅏㄱㅗㅐㄱㅗㅣㅇㅜㅓㅇㅜㅔㅇㅜㅣㅇㅡㅣ".forEach { c.inputJamo(it) }
        assertEquals("과괘괴워웨위의", c.getText())

        // Backspace on 의 -> 으 -> ㅇ -> empty of last char
        c.backspace()
        assertEquals("과괘괴워웨위으", c.getText())
        c.backspace()
        assertEquals("과괘괴워웨위ㅇ", c.getText())
        c.backspace()
        assertEquals("과괘괴워웨위", c.getText())
    }

    @Test
    fun compoundJongseong_andSplittingOnNextVowel() {
        val c = HangulComposer()
        // 닭 + ㅏ -> 달가
        "ㄷㅏㄹㄱ".forEach { c.inputJamo(it) }
        assertEquals("닭", c.getText())

        c.inputJamo('ㅏ')
        assertEquals("달가", c.getText())

        // Backspace while composing 가 -> 달ㄱ -> 달 -> 다(committed delete)
        c.backspace()
        assertEquals("달ㄱ", c.getText())
        c.backspace()
        assertEquals("달", c.getText())
        c.backspace()
        assertEquals("", c.getText())
    }

    @Test
    fun singleJongseong_splitsToNextSyllableOnVowel() {
        val c = HangulComposer()
        // 한 + ㅏ -> 하나
        "ㅎㅏㄴㅏ".forEach { c.inputJamo(it) }
        assertEquals("하나", c.getText())

        // 안녕하세요
        val hello = HangulComposer()
        "ㅇㅏㄴㄴㅕㅇㅎㅏㅅㅔㅇㅛ".forEach { hello.inputJamo(it) }
        assertEquals("안녕하세요", hello.getText())
    }

    @Test
    fun nonJongseongDoubleConsonants_startNewSyllable() {
        val c = HangulComposer()
        // 아 + ㅃ + ㅏ -> 아빠
        "ㅇㅏㅃㅏ".forEach { c.inputJamo(it) }
        assertEquals("아빠", c.getText())

        val c2 = HangulComposer()
        // 어 + ㄸ + ㅓ + ㅎ + ㄱ + ㅔ -> 어떻게
        "ㅇㅓㄸㅓㅎㄱㅔ".forEach { c2.inputJamo(it) }
        assertEquals("어떻게", c2.getText())
    }

    @Test
    fun mixedKoreanEnglishAndSetText() {
        val c = HangulComposer()
        c.setText("FireTV ")
        "ㅇㅠㅌㅠㅂㅡ".forEach { c.inputJamo(it) }
        c.inputLiteral(" 4K")
        assertEquals("FireTV 유튜브 4K", c.getText())
    }

    @Test
    fun backspaceOnCompoundJongseong_keepsFirstJongseong() {
        val c = HangulComposer()
        "ㅇㅓㅂㅅ".forEach { c.inputJamo(it) }
        assertEquals("없", c.getText())

        c.backspace()
        assertEquals("업", c.getText())
        c.backspace()
        assertEquals("어", c.getText())
        c.backspace()
        assertEquals("ㅇ", c.getText())
        c.backspace()
        assertEquals("", c.getText())
    }
}
