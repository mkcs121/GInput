package com.jetpiggy.ginput.engine

/**
 * 英文記憶：使用者經常寫入的英文單字、專有名詞或自創詞和次數。
 * 寫入過 REMEMBER_AFTER 次或以上的字詞，會在英文建議排前並以記憶字樣式標示。
 * 只存在手機上；onChanged 收到最新的全部內容（最近記下的排最後），由呼叫者負責儲存。所有方法都要在同一個執行緒呼叫。
 */
class EnglishMemory(
    initial: List<LearnedWord> = emptyList(),
    private val onChanged: (List<LearnedWord>) -> Unit = {},
    /** 最多記多少個字詞；超過就刪到九成。 */
    private val maxWords: Int = MAX_WORDS,
) {
    /** 鍵是只保留小寫英文字母的正規化字串；次序由舊到新。 */
    private val entries = LinkedHashMap<String, LearnedWord>()

    init {
        for (item in initial) {
            val cleaned = item.word.trim()
            val key = normalizeKey(cleaned) ?: continue
            if (item.count > 0) {
                entries.remove(key)
                entries[key] = LearnedWord(cleaned, item.count)
            }
        }
        if (entries.size > maxWords) trim()
    }

    fun isRemembered(word: String): Boolean {
        val key = normalizeKey(word.trim()) ?: return false
        return (entries[key]?.count ?: 0) >= REMEMBER_AFTER
    }

    /** 有沒有已成為記憶字的字詞以 prefix 開頭（供連打判斷英文用）。 */
    fun hasPrefix(prefix: String): Boolean {
        val key = prefix.lowercase().filter { it in 'a'..'z' }
        if (key.isEmpty()) return false
        return entries.any { (entryKey, item) -> item.count >= REMEMBER_AFTER && entryKey.startsWith(key) }
    }

    /** 找出以 prefix 開頭的記憶字，按次數多優先、最近使用優先、字長較短優先排序。 */
    fun suggestions(prefix: String, limit: Int): List<String> {
        val key = prefix.lowercase().filter { it in 'a'..'z' }
        if (key.isEmpty() || limit <= 0) return emptyList()
        return entries.entries.withIndex()
            .filter { (_, entry) -> entry.value.count >= REMEMBER_AFTER && entry.key.startsWith(key) }
            .sortedWith(
                compareByDescending<IndexedValue<Map.Entry<String, LearnedWord>>> { it.value.value.count }
                    .thenByDescending { it.index }
                    .thenBy { it.value.key.length },
            )
            .take(limit)
            .map { it.value.value.word }
    }

    fun record(word: String) {
        val cleaned = word.trim()
        val key = normalizeKey(cleaned) ?: return
        val old = entries.remove(key)
        val display = if (old == null) cleaned else resolveDisplayWord(old.word, cleaned)
        entries[key] = LearnedWord(display, (old?.count ?: 0) + 1)
        if (entries.size > maxWords) trim()
        onChanged(snapshot())
    }

    fun forget(word: String) {
        val key = normalizeKey(word.trim()) ?: return
        if (entries.remove(key) != null) onChanged(snapshot())
    }

    /** 設定頁的「清除全部記憶」。即使本來已經是空的，也通知儲存，確保檔案清空。 */
    fun clear() {
        entries.clear()
        onChanged(emptyList())
    }

    /** 太多的話，刪掉次數最少的；一樣少的，先刪最舊的。 */
    private fun trim() {
        val excess = entries.size - maxWords * 9 / 10
        val oldest = entries.entries.withIndex()
            .sortedWith(compareBy<IndexedValue<Map.Entry<String, LearnedWord>>> { it.value.value.count }.thenBy { it.index })
            .take(excess)
            .map { it.value.key }
        for (key in oldest) entries.remove(key)
    }

    private fun snapshot(): List<LearnedWord> = entries.values.toList()

    companion object {
        const val REMEMBER_AFTER = 2
        const val MAX_WORDS = 5_000
        const val MIN_KEY_LENGTH = 2
        const val MAX_KEY_LENGTH = 40
        private const val MAX_WORD_LENGTH = 48

        /** 只接受由英文字母（及可選的 ' 或 -）組成、長度合適的字詞。 */
        internal fun normalizeKey(word: String): String? {
            if (word.isEmpty() || word.length > MAX_WORD_LENGTH) return null
            if (!word.all { it in 'a'..'z' || it in 'A'..'Z' || it == '\'' || it == '-' }) return null
            val key = word.lowercase().filter { it in 'a'..'z' }
            if (key.length !in MIN_KEY_LENGTH..MAX_KEY_LENGTH) return null
            return key
        }

        /**
         * 決定保留哪一種大小寫：
         * - 含內部大寫或全大寫縮寫（例如 GInput、GitHub、iPhone、API）優先保留，避免偶爾全小寫輸入沖淡專有名詞。
         * - 普通單字若同時出現過全小寫和僅首字母大寫（例如句首自動大寫 Hello 與句中 hello），保留全小寫。
         * - 每次都只以首字母大寫輸入的專有名詞（例如 Tokyo），則保留首字母大寫。
         */
        private fun resolveDisplayWord(old: String, incoming: String): String {
            val oldInternalUpper = old.hasInternalUpper()
            val newInternalUpper = incoming.hasInternalUpper()
            return when {
                newInternalUpper -> incoming
                oldInternalUpper && incoming.isAllLowercase() -> old
                old.isAllLowercase() && incoming.isTitleCaseOnly() -> old
                old.isTitleCaseOnly() && incoming.isAllLowercase() -> incoming
                else -> incoming
            }
        }

        private fun String.hasInternalUpper(): Boolean = drop(1).any { it.isUpperCase() }
        private fun String.isAllLowercase(): Boolean = none { it.isUpperCase() }
        private fun String.isTitleCaseOnly(): Boolean =
            first().isUpperCase() && drop(1).none { it.isUpperCase() }
    }
}

data class LearnedWord(val word: String, val count: Int)
