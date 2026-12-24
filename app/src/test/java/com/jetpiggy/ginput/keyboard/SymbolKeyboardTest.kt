package com.jetpiggy.ginput.keyboard

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SymbolKeyboardTest {

    @Test
    fun commonSymbolsContainAllDigitsAndProgrammingAsciiSymbols() {
        val flat = CommonSymbols.flatten()
        assertEquals(flat.size, flat.toSet().size)

        val expectedDigits = ('0'..'9').map(Char::toString)
        val expectedProgramming = listOf(
            "@", "#", "$", "%", "^", "&", "*", "-", "_", "+", "=",
            "(", ")", "[", "]", "{", "}", "<", ">", "/", "\\", "|",
            "\"", "'", "`", ":", ";", "~", "!", "?",
        )

        for (symbol in expectedDigits + expectedProgramming) {
            assertTrue("常用符號頁缺少 $symbol", symbol in flat)
        }
        assertEquals(4, CommonSymbols.size)
    }

    @Test
    fun moreSymbolsHaveNoDuplicatesOrOverlapWithCommon() {
        val common = CommonSymbols.flatten().toSet()
        val more = MoreSymbols.flatten()
        assertEquals(more.size, more.toSet().size)
        assertTrue(more.none { it in common })
        assertEquals(3, MoreSymbols.size)
    }

    @Test
    fun denseAndCompactSymbolRowsUseAdjustedPaddingAndReadableFonts() {
        assertEquals(KeyPaddingX, symbolKeyPaddingX(10))
        assertEquals(2.dp, symbolKeyPaddingX(11))
        assertEquals(KeyPaddingX, symbolKeyPaddingX(7, isLastRow = true))
        assertEquals(2.dp, symbolKeyPaddingX(8, isLastRow = true))

        assertEquals(KeyPaddingY, symbolKeyPaddingY(52.dp))
        assertEquals(3.dp, symbolKeyPaddingY(40.5.dp))
        assertEquals(2.dp, symbolKeyPaddingY(28.5.dp))

        // 標準 4 行常用頁（開數字行時每行 52dp）字級保持清晰。
        val standard10 = symbolFontSize("1", rowHeight = 52.dp, keyCount = 10)
        val standard11 = symbolFontSize("{", rowHeight = 52.dp, keyCount = 11)
        assertTrue(standard10.value in 18f..20f)
        assertTrue(standard11.value in 17f..19f)

        // 手機打橫 4 行（28.5dp）字級仍可讀且不小於下限。
        val landscapeSingle = symbolFontSize("{", rowHeight = 28.5.dp, keyCount = 11)
        val landscapeMulti = symbolFontSize("……", rowHeight = 28.5.dp, keyCount = 10)
        assertTrue(landscapeSingle.value >= 13f)
        assertTrue(landscapeMulti.value >= 11f)
    }

    @Test
    fun hidingKeyboardResetsSymbolAndEmojiPagesBackToLetters() {
        assertEquals(Page.Letters, Page.Symbols.afterKeyboardHidden())
        assertEquals(Page.Letters, Page.MoreSymbols.afterKeyboardHidden())
        assertEquals(Page.Letters, Page.Emoji.afterKeyboardHidden())
        assertEquals(Page.Letters, Page.Letters.afterKeyboardHidden())
        // 其他面板維持原本行為（例如同一個文字框內的翻譯／改寫面板）
        assertEquals(Page.Translate, Page.Translate.afterKeyboardHidden())
        assertEquals(Page.Rewrite, Page.Rewrite.afterKeyboardHidden())
        assertEquals(Page.Handwriting, Page.Handwriting.afterKeyboardHidden())
    }
}
