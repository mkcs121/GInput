package com.jetpiggy.ginput.engine

import com.jetpiggy.ginput.typing.FakeEditor
import com.jetpiggy.ginput.typing.FieldState
import com.jetpiggy.ginput.typing.TypingSession
import com.jetpiggy.ginput.typing.TypingSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnglishPhraseMemoryTest {

    private val dictionary = FakeDictionary(
        englishWords = listOf("with", "what", "when", "the", "that", "this", "hell", "hello", "weather"),
    )

    @Test
    fun remembersFrequentSentenceAndPredictsNextWordsWithoutTypingLetters() {
        val english = EnglishMemory()
        val phrases = EnglishPhraseMemory()
        val engine = CandidateEngine(dictionary, english = english, englishPhrases = phrases)
        val editor = FakeEditor()
        val session = TypingSession(editor, engine = { engine }, settings = { TypingSettings() })

        // 連續輸入兩次 "What the hell"（以句號分段，讓兩次都是獨立句子）。
        repeat(2) {
            for (ch in "What") session.letter(ch)
            session.space()
            for (ch in "the") session.letter(ch)
            session.space()
            for (ch in "hell") session.letter(ch)
            session.symbol(".")
            session.space()
        }

        // 第三次：只打 "w"，候選列應把 "What" 排在最前。
        session.letter('w')
        assertEquals("What", session.state.englishSuggestions[1])

        // 點選 "What" 後，尚未輸入任何字母，候選列直接出現 "the"。
        session.englishSuggestion("What")
        assertEquals(listOf("the"), session.state.englishNextWords)

        // 直接點選 "the"，尚未輸入任何字母，候選列接著出現 "hell"。
        session.englishNextWord("the")
        assertEquals(listOf("hell"), session.state.englishNextWords)

        // 再點選 "hell"，完整寫入 "What the hell "。
        session.englishNextWord("hell")
        assertTrue(editor.text.endsWith("What the hell "))
    }

    @Test
    fun trigramContextOutranksGenericBigram() {
        val phrases = EnglishPhraseMemory()
        repeat(3) { phrases.record(listOf("love", "the"), "weather") }
        repeat(2) { phrases.record(listOf("What", "the"), "hell") }

        // "What the" 優先用 2 字上文命中 "hell"，再補 1 字上文 "the" -> "weather"。
        assertEquals(listOf("hell", "weather"), phrases.nextWords(listOf("What", "the")))
        // 只有 1 字上文 "the" 時，按次數 "weather" 排前。
        assertEquals(listOf("weather", "hell"), phrases.nextWords(listOf("the")))
    }

    @Test
    fun typingPrefixAfterPreviousWordBoostsPhraseNextWord() {
        val english = EnglishMemory()
        val phrases = EnglishPhraseMemory()
        val engine = CandidateEngine(dictionary, english = english, englishPhrases = phrases)
        val editor = FakeEditor()
        val session = TypingSession(editor, engine = { engine }, settings = { TypingSettings() })

        repeat(2) {
            for (ch in "What") session.letter(ch)
            session.space()
            for (ch in "the") session.letter(ch)
            session.space()
            for (ch in "hell") session.letter(ch)
            session.symbol(".")
            session.space()
        }

        for (ch in "What") session.letter(ch)
        session.space()
        // 打 "t" 時，"the" 由句子記憶排到最前。
        session.letter('t')
        assertEquals("the", session.state.englishSuggestions[1])
    }

    @Test
    fun trailingWordsStopsAtPunctuationNewlineAndChinese() {
        assertEquals(listOf("What", "the"), EnglishPhraseMemory.trailingWords("What the "))
        assertEquals(listOf("What"), EnglishPhraseMemory.trailingWords("你好 What "))
        assertEquals(emptyList<String>(), EnglishPhraseMemory.trailingWords("What. "))
        assertEquals(emptyList<String>(), EnglishPhraseMemory.trailingWords("What\n"))
        assertEquals(listOf("What"), EnglishPhraseMemory.trailingWords("Hello, What "))
    }

    @Test
    fun forgetRemovesNextWordPredictionImmediately() {
        val english = EnglishMemory()
        val phrases = EnglishPhraseMemory()
        val engine = CandidateEngine(dictionary, english = english, englishPhrases = phrases)
        val editor = FakeEditor()
        val session = TypingSession(editor, engine = { engine }, settings = { TypingSettings() })

        repeat(2) {
            for (ch in "What") session.letter(ch)
            session.space()
            for (ch in "the") session.letter(ch)
            session.symbol(".")
            session.space()
        }

        for (ch in "What") session.letter(ch)
        session.space()
        assertEquals(listOf("the"), session.state.englishNextWords)

        // 長按忘記接字預測中的 "the" 後，立即從預測列消失，但單字 "the" 本身仍可存在。
        session.forget("the")
        assertEquals(emptyList<String>(), session.state.englishNextWords)
        assertTrue(engine.isRememberedEnglish("the"))
    }

    @Test
    fun respectsRememberCandidatesOffAndNonLearningFields() {
        val english = EnglishMemory()
        val phrases = EnglishPhraseMemory()
        val engine = CandidateEngine(dictionary, english = english, englishPhrases = phrases)
        val editor = FakeEditor()
        var settings = TypingSettings(engine = EngineSettings(rememberCandidates = false))
        val session = TypingSession(editor, engine = { engine }, settings = { settings })

        repeat(2) {
            for (ch in "What") session.letter(ch)
            session.space()
            for (ch in "the") session.letter(ch)
            session.space()
        }
        assertEquals(emptyList<String>(), phrases.nextWords(listOf("What")))

        settings = TypingSettings(engine = EngineSettings(rememberCandidates = true))
        session.startField(FieldState(learning = false))
        repeat(2) {
            for (ch in "secret") session.letter(ch)
            session.space()
            for (ch in "phrase") session.letter(ch)
            session.space()
        }
        assertEquals(emptyList<String>(), phrases.nextWords(listOf("secret")))
    }
}
