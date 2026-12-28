package com.jetpiggy.ginput.dictionary

import android.content.Context
import com.jetpiggy.ginput.engine.LearnedWord
import java.io.File

/**
 * 英文記憶的檔案，放在 noBackupFilesDir，不會隨 Android 備份離開手機（ADR 0001）。
 * 每行是「字詞<Tab>次數」，由舊到新。讀寫都會碰檔案，不要在主執行緒呼叫。
 * 「清除全部記憶」和記憶字共用 CandidateMemoryFile.clears。
 */
object EnglishMemoryFile {

    private fun file(context: Context) = File(File(context.noBackupFilesDir, "memory"), "english.tsv")

    fun load(context: Context): List<LearnedWord> {
        val file = file(context)
        if (!file.exists()) return emptyList()
        return file.readLines().mapNotNull { line ->
            val parts = line.split('\t')
            val count = parts.getOrNull(1)?.toIntOrNull()
            if (parts.size == 2 && parts[0].isNotEmpty() && count != null && count > 0) {
                LearnedWord(parts[0], count)
            } else {
                null
            }
        }
    }

    fun save(context: Context, words: List<LearnedWord>) {
        val file = file(context)
        val dir = checkNotNull(file.parentFile)
        dir.mkdirs()
        val partial = File(dir, "${file.name}.partial")
        partial.writeText(words.joinToString("") { "${it.word}\t${it.count}\n" })
        check(partial.renameTo(file)) { "無法儲存英文記憶" }
    }

    fun delete(context: Context) {
        file(context).delete()
    }
}
