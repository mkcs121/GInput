package com.jetpiggy.ginput.engine

import com.jetpiggy.ginput.typing.FakeEditor
import com.jetpiggy.ginput.typing.FieldState
import com.jetpiggy.ginput.typing.TypingSession
import com.jetpiggy.ginput.typing.TypingSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnglishMemoryTest {

    private val dictionary = FakeDictionary(
        englishWords = listOf("help", "hello", "helium", "ginger", "ginkgo"),
    )

    @Test
    fun rememberedDictionaryWordIsPromotedAheadOfBuiltInWords() {
        val memory = EnglishMemory(listOf(LearnedWord("hello", 2)))
        val engine = CandidateEngine(dictionary, english = memory)
        assertEquals(listOf("hello", "help", "helium"), engine.englishSuggestions("hel"))
        assertEquals(listOf("help", "hello", "helium"), engine.englishSuggestions("hel", useMemory = false))
    }

    @Test
    fun oneEntryIsNotEnoughToRemember() {
        val memory = EnglishMemory()
        memory.record("jetpiggy")
        assertFalse(memory.isRemembered("jetpiggy"))
        val engine = CandidateEngine(dictionary, english = memory)
        assertEquals(emptyList<String>(), engine.englishSuggestions("jet"))
    }

    @Test
    fun customWordsAndProperNounsAreRememberedWithCasing() {
        val memory = EnglishMemory()
        memory.record("GInput")
        memory.record("GInput")
        memory.record("jetpiggy")
        memory.record("jetpiggy")
        memory.record("Tokyo")
        memory.record("Tokyo")

        val engine = CandidateEngine(dictionary, english = memory)
        assertEquals(listOf("GInput", "ginger", "ginkgo"), engine.englishSuggestions("gin"))
        assertEquals(listOf("GInput"), engine.englishSuggestions("ginput"))
        assertEquals(listOf("jetpiggy"), engine.englishSuggestions("jet"))
        assertEquals(listOf("Tokyo"), engine.englishSuggestions("tok"))
        assertTrue(engine.isRememberedEnglish("GInput"))
        assertTrue(engine.isRememberedEnglish("ginput"))
    }

    @Test
    fun sentenceStartCapitalizationDoesNotForceProperNounCasingForCommonWords() {
        val memory = EnglishMemory()
        memory.record("Hello")
        memory.record("hello")
        val engine = CandidateEngine(dictionary, english = memory)
        assertEquals(listOf("hello", "help", "helium"), engine.englishSuggestions("hel"))
        assertEquals(listOf("Hello", "Help", "Helium"), engine.englishSuggestions("Hel"))

        // 之後再在句首打一次大寫，也不會把原本的小寫蓋掉。
        memory.record("Hello")
        assertEquals(listOf("hello", "help", "helium"), engine.englishSuggestions("hel"))
    }

    @Test
    fun mixedCaseProperNounSurvivesOccasionalLowercaseTyping() {
        val memory = EnglishMemory()
        memory.record("GInput")
        memory.record("ginput")
        val engine = CandidateEngine(dictionary, english = memory)
        assertEquals(listOf("GInput", "ginger", "ginkgo"), engine.englishSuggestions("gin"))
    }

    @Test
    fun moreFrequentAndMoreRecentWordsRankFirst() {
        val memory = EnglishMemory()
        repeat(2) { memory.record("alphaOne") }
        repeat(2) { memory.record("alphaTwo") }
        repeat(3) { memory.record("alphaThree") }
        assertEquals(listOf("alphaThree", "alphaTwo", "alphaOne"), memory.suggestions("alpha", limit = 5))
    }

    @Test
    fun singleLetterAndInvalidStringsAreIgnored() {
        val memory = EnglishMemory()
        repeat(3) { memory.record("a") }
        repeat(3) { memory.record("I") }
        repeat(3) { memory.record("hello123") }
        assertFalse(memory.isRemembered("a"))
        assertFalse(memory.isRemembered("I"))
        assertFalse(memory.isRemembered("hello123"))
    }

    @Test
    fun forgetAndClearNotifyStore() {
        val saved = mutableListOf<List<LearnedWord>>()
        val memory = EnglishMemory(onChanged = { saved += it })
        memory.record("GInput")
        memory.record("GInput")
        assertTrue(memory.isRemembered("GInput"))
        memory.forget("ginput")
        assertFalse(memory.isRemembered("GInput"))
        memory.clear()
        assertEquals(emptyList<LearnedWord>(), saved.last())
    }

    @Test
    fun trimsLeastUsedAndOldestWhenExceedingMaxWords() {
        val memory = EnglishMemory(maxWords = 10)
        // 先寫入 10 個（其中 w0 次數較高，w1 最舊且次數最低）。
        repeat(3) { memory.record("wordZero") }
        for (i in 1..9) memory.record("word$i".replace(Regex("\\d")) { ('a' + it.value.toInt()).toString() })
        // 第 11 個觸發修剪（10 * 9 / 10 = 9，刪掉 2 個最舊且次數最低的）。
        memory.record("wordExtra")
        assertTrue(memory.isRemembered("wordZero"))
        assertFalse(memory.isRemembered("wordb"))
    }

    @Test
    fun typingSessionRecordsPromotesMarksAndForgetsEnglishWords() {
        val memory = EnglishMemory()
        val engine = CandidateEngine(dictionary, english = memory)
        val editor = FakeEditor()
        var settings = TypingSettings()
        val session = TypingSession(editor, engine = { engine }, settings = { settings })

        // 寫入兩次自創專有名詞 GInput。
        for (ch in "GInput") session.letter(ch)
        session.space()
        for (ch in "GInput") session.letter(ch)
        session.enter()

        // 打前綴 gin 時，GInput 排在 built-in 的 ginger/ginkgo 前面，並標為記憶字。
        for (ch in "gin") session.letter(ch)
        assertEquals(listOf("gin", "GInput", "ginger", "ginkgo"), session.state.englishSuggestions)
        assertTrue("GInput" in session.state.rememberedEnglish)

        // 長按忘記後立即移出。
        session.forget("GInput")
        assertEquals(listOf("gin", "ginger", "ginkgo"), session.state.englishSuggestions)
        assertFalse("GInput" in session.state.rememberedEnglish)

        // 關閉記憶字或在不學習欄位下不記錄。
        session.delete(); session.delete(); session.delete()
        settings = TypingSettings(engine = EngineSettings(rememberCandidates = false))
        for (ch in "jetpiggy") session.letter(ch)
        session.space()
        for (ch in "jetpiggy") session.letter(ch)
        session.space()
        assertFalse(memory.isRemembered("jetpiggy"))

        settings = TypingSettings(engine = EngineSettings(rememberCandidates = true))
        session.startField(FieldState(learning = false))
        for (ch in "secretWord") session.letter(ch)
        session.space()
        for (ch in "secretWord") session.letter(ch)
        session.space()
        assertFalse(memory.isRemembered("secretWord"))
    }
}
