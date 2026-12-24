package com.jetpiggy.ginput.keyboard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 自訂主題的相片背景檔案：存在 noBackupFilesDir，只留於這部手機、不隨系統備份。
 * 複製時先縮小至合適尺寸並自動校正方向，避免輸入法進程佔用過多記憶體。
 */
internal object ThemePhotoFile {
    private const val TAG = "GInput"
    private const val DIR_NAME = "theme"
    private const val FILE_NAME = "background.jpg"
    private const val MAX_EDGE_PX = 1440
    private const val JPEG_QUALITY = 88

    private fun file(context: Context): File = File(File(context.noBackupFilesDir, DIR_NAME), FILE_NAME)

    /** 從相片挑選器傳回的 Uri 讀取並縮放儲存；成功回傳 true。 */
    fun save(context: Context, uri: Uri): Boolean {
        val bitmap = decodeScaledBitmap(context, uri) ?: return false
        val target = file(context)
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, "$FILE_NAME.tmp")
        return try {
            temp.outputStream().use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) return false
            }
            if (target.exists()) target.delete()
            temp.renameTo(target)
        } catch (e: Exception) {
            Log.w(TAG, "無法儲存相片背景", e)
            temp.delete()
            false
        } finally {
            bitmap.recycle()
        }
    }

    /** 刪除已儲存的相片背景。 */
    fun delete(context: Context) {
        val target = file(context)
        if (target.exists()) target.delete()
    }

    /** 載入已儲存的相片背景；檔案不存在或讀取失敗時回傳 null。 */
    fun loadBitmap(context: Context): ImageBitmap? {
        val target = file(context)
        if (!target.isFile) return null
        return runCatching { BitmapFactory.decodeFile(target.absolutePath)?.asImageBitmap() }.getOrNull()
    }

    /**
     * 使用 Android 9+ 內置的 ImageDecoder 一次解碼（自動支援 JPEG/PNG/WebP/HEIF 與 EXIF 旋轉）；
     * 若遇特殊來源失敗，則回退至 BitmapFactory。
     */
    private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? {
        val decoded = runCatching {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val longest = max(w, h)
                if (longest > MAX_EDGE_PX) {
                    val scale = MAX_EDGE_PX.toFloat() / longest.toFloat()
                    decoder.setTargetSize(
                        (w * scale).roundToInt().coerceAtLeast(1),
                        (h * scale).roundToInt().coerceAtLeast(1),
                    )
                }
            }
        }.onFailure { Log.w(TAG, "ImageDecoder 讀取相片背景失敗，改用 BitmapFactory", it) }.getOrNull()
        if (decoded != null) return decoded

        return runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val openedBounds = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
                true
            } ?: false
            if (!openedBounds || bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            val options = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight)
            }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }
        }.onFailure { Log.w(TAG, "BitmapFactory 讀取相片背景失敗", it) }.getOrNull()
    }

    private fun computeSampleSize(width: Int, height: Int): Int {
        var sample = 1
        var longest = max(width, height)
        while (longest / 2 >= MAX_EDGE_PX) {
            sample *= 2
            longest /= 2
        }
        return sample
    }
}
