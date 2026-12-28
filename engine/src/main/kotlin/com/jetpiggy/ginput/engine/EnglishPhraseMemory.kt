package com.jetpiggy.ginput.engine

/**
 * 英文句子接字記憶：記住使用者經常連續輸入的英文詞組與句子（同時記錄前 1 個字與前 2 個字的接字關係）。
 * 寫入過 REMEMBER_AFTER 次或以上的接字，在剛輸入完前一個英文字、尚未輸入下一個字母時就會直接出現在候選列；
 * 開始輸入字母後亦會優先把吻合前綴的接字排在最前。
 * 只存在手機上；onChanged 收到最新的全部內容（最近記下的排最後），由呼叫者負責儲存。所有方法都要在同一個執行緒呼叫。
 */
class EnglishPhraseMemory(
    initial: List<LearnedEnglishTransition> = emptyList(),
    private val onChanged: (List<LearnedEnglishTransition>) -> Unit = {},
    /** 最多記多少條接字紀錄；超過就刪到九成。 */
    private val maxTransitions: Int = MAX_TRANSITIONS,
) {
    /** 鍵是「正規化上文<Tab>正規化下一個字」；次序由舊到新。 */
    private val entries = LinkedHashMap<String, LearnedEnglishTransition>()

    init {
        for (item in initial) {
            val context = normalizeContext(item.context) ?: continue
            val nextDisplay = item.next.trim()
            val nextKey = normalizeWordKey(nextDisplay) ?: continue
            if (item.count > 0) {
                val mapKey = "$context\t$nextKey"
                entries.remove(mapKey)
                entries[mapKey] = LearnedEnglishTransition(context, nextDisplay, item.count)
            }
        }
        if (entries.size > maxTransitions) trim()
    }

    /** 記錄 previousWords 後面接著 nextWord 的搭配（同時更新 1 字與 2 字上文）。 */
    fun record(previousWords: List<String>, nextWord: String) {
        val cleanedNext = nextWord.trim()
        val nextKey = normalizeWordKey(cleanedNext) ?: return
        val normalizedPrev = previousWords.mapNotNull { normalizeWordKey(it.trim()) }
        if (normalizedPrev.isEmpty()) return

        val contexts = buildList {
            add(normalizedPrev.last())
            if (normalizedPrev.size >= 2) {
                add("${normalizedPrev[normalizedPrev.size - 2]} ${normalizedPrev.last()}")
            }
        }

        for (context in contexts) {
            val mapKey = "$context\t$nextKey"
            val old = entries.remove(mapKey)
            val display = if (old == null) cleanedNext else resolveDisplayWord(old.next, cleanedNext)
            entries[mapKey] = LearnedEnglishTransition(context, display, (old?.count ?: 0) + 1)
        }
        if (entries.size > maxTransitions) trim()
        onChanged(snapshot())
    }

    /** 根據前面 1 至 2 個英文字，預測下一個最常接的英文字（2 字上文優先，再補 1 字上文）。 */
    fun nextWords(previousWords: List<String>, limit: Int = DEFAULT_LIMIT): List<String> =
        query(previousWords, prefix = null, limit = limit)

    /** 根據前面 1 至 2 個英文字與已輸入的前綴，找出吻合的常用接字（供英文建議排序提升用）。 */
    fun nextWordsWithPrefix(previousWords: List<String>, prefix: String, limit: Int = DEFAULT_LIMIT): List<String> {
        val key = prefix.lowercase().filter { it in 'a'..'z' }
        if (key.isEmpty()) return emptyList()
        return query(previousWords, prefix = key, limit = limit)
    }

    private fun query(previousWords: List<String>, prefix: String?, limit: Int): List<String> {
        if (limit <= 0) return emptyList()
        val normalizedPrev = previousWords.mapNotNull { normalizeWordKey(it.trim()) }
        if (normalizedPrev.isEmpty()) return emptyList()

        val trigramContext = if (normalizedPrev.size >= 2) {
            "${normalizedPrev[normalizedPrev.size - 2]} ${normalizedPrev.last()}"
        } else {
            null
        }
        val bigramContext = normalizedPrev.last()

        val result = ArrayList<String>(limit)
        val seen = HashSet<String>()

        fun collect(context: String) {
            val matches = entries.entries.withIndex()
                .filter { (_, entry) ->
                    val item = entry.value
                    if (item.context != context || item.count < REMEMBER_AFTER) return@filter false
                    if (prefix == null) true else entry.key.substringAfter('\t').startsWith(prefix)
                }
                .sortedWith(
                    compareByDescending<IndexedValue<Map.Entry<String, LearnedEnglishTransition>>> { it.value.value.count }
                        .thenByDescending { it.index },
                )
            for ((_, entry) in matches) {
                val word = entry.value.next
                if (seen.add(word.lowercase())) {
                    result += word
                    if (result.size >= limit) return
                }
            }
        }

        if (trigramContext != null) collect(trigramContext)
        if (result.size < limit) collect(bigramContext)
        return result
    }

    /** 忘記目前上文後面接著 nextWord 的接字記憶。 */
    fun forget(previousWords: List<String>, nextWord: String) {
        val nextKey = normalizeWordKey(nextWord.trim()) ?: return
        val normalizedPrev = previousWords.mapNotNull { normalizeWordKey(it.trim()) }
        if (normalizedPrev.isEmpty()) return
        var removed = false
        if (entries.remove("${normalizedPrev.last()}\t$nextKey") != null) removed = true
        if (normalizedPrev.size >= 2) {
            val trigram = "${normalizedPrev[normalizedPrev.size - 2]} ${normalizedPrev.last()}"
            if (entries.remove("$trigram\t$nextKey") != null) removed = true
        }
        if (removed) onChanged(snapshot())
    }

    /** 設定頁的「清除全部記憶」。即使本來已經是空的，也通知儲存，確保檔案清空。 */
    fun clear() {
        entries.clear()
        onChanged(emptyList())
    }

    /** 太多的話，刪掉次數最少的；一樣少的，先刪最舊的。 */
    private fun trim() {
        val excess = entries.size - maxTransitions * 9 / 10
        val oldest = entries.entries.withIndex()
            .sortedWith(compareBy<IndexedValue<Map.Entry<String, LearnedEnglishTransition>>> { it.value.value.count }.thenBy { it.index })
            .take(excess)
            .map { it.value.key }
        for (key in oldest) entries.remove(key)
    }

    private fun snapshot(): List<LearnedEnglishTransition> = entries.values.toList()

    companion object {
        const val REMEMBER_AFTER = 2
        const val MAX_TRANSITIONS = 10_000
        const val DEFAULT_LIMIT = 5
        private const val MAX_WORD_LENGTH = 48
        private const val MAX_KEY_LENGTH = 40

        /**
         * 從游標前的文字尾端抽取最多 maxWords 個相連的英文字（以空白分隔）。
         * 遇到標點、換行或中文即停止，確保跨句或中英邊界不會誤接。
         */
        fun trailingWords(before: String, maxWords: Int = 2): List<String> {
            if (before.isEmpty() || maxWords <= 0) return emptyList()
            var end = before.length
            while (end > 0 && before[end - 1] == ' ') end--
            if (end == 0) return emptyList()

            val collected = ArrayList<String>(maxWords)
            while (end > 0 && collected.size < maxWords) {
                var start = end
                while (start > 0 && before[start - 1].isWordChar()) start--
                if (start == end) break
                val token = before.substring(start, end)
                if (normalizeWordKey(token) == null) break
                // 詞前面若緊貼非空白字元（例如標點或中文），只取這個詞就停，不再往前串。
                collected += token
                if (start == 0) break
                if (before[start - 1] != ' ') break
                end = start
                while (end > 0 && before[end - 1] == ' ') end--
            }
            return collected.asReversed()
        }

        internal fun normalizeWordKey(word: String): String? {
            if (word.isEmpty() || word.length > MAX_WORD_LENGTH) return null
            if (!word.all { it.isWordChar() }) return null
            val key = word.lowercase().filter { it in 'a'..'z' }
            if (key.isEmpty() || key.length > MAX_KEY_LENGTH) return null
            return key
        }

        private fun normalizeContext(context: String): String? {
            val parts = context.trim().split(' ').filter { it.isNotEmpty() }
            if (parts.size !in 1..2) return null
            val normalized = parts.map { normalizeWordKey(it) ?: return null }
            return normalized.joinToString(" ")
        }

        private fun Char.isWordChar(): Boolean =
            this in 'a'..'z' || this in 'A'..'Z' || this == '\'' || this == '-'

        private fun resolveDisplayWord(old: String, incoming: String): String {
            val oldInternalUpper = old.drop(1).any { it.isUpperCase() }
            val newInternalUpper = incoming.drop(1).any { it.isUpperCase() }
            val oldAllLower = old.none { it.isUpperCase() }
            val newAllLower = incoming.none { it.isUpperCase() }
            val oldTitleOnly = old.first().isUpperCase() && !oldInternalUpper
            val newTitleOnly = incoming.first().isUpperCase() && !newInternalUpper
            return when {
                newInternalUpper -> incoming
                oldInternalUpper && newAllLower -> old
                oldAllLower && newTitleOnly -> old
                oldTitleOnly && newAllLower -> incoming
                else -> incoming
            }
        }
    }
}

data class LearnedEnglishTransition(val context: String, val next: String, val count: Int)
