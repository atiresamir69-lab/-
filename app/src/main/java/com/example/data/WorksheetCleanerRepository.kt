package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

private const val TAG = "WorksheetAiRepo"

data class ScannedPage(
    val id: String,
    val bitmap: Bitmap,
    val width: Int,
    val height: Int,
)

interface AiRepository {
    suspend fun cleanWorksheetImage(sourceBitmap: Bitmap): Bitmap
}

class FirebaseWorksheetCleanerRepository : AiRepository {

    private val model by lazy {
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
        }
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = config,
        )
    }

    override suspend fun cleanWorksheetImage(sourceBitmap: Bitmap): Bitmap {
        try {
            val response = withTimeout(60_000L) {
                model.generateContent(
                    content {
                        image(sourceBitmap)
                        text(CLEAN_WORKSHEET_PROMPT)
                    },
                )
            }

            val imagePart = response.candidates.firstOrNull()
                ?.content
                ?.parts
                ?.filterIsInstance<ImagePart>()
                ?.firstOrNull()

            return imagePart?.image
                ?: throw IllegalStateException(
                    "لم يُرجع نموذج Gemini صورة منظفة. تأكد من تفعيل الفوترة وحصة نموذج الصور في مشروع Firebase.",
                )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Worksheet cleaning timed out after 60s", e)
            throw IllegalStateException("انتهت مهلة معالجة الصورة (60 ثانية). تحقق من الإنترنت وأعد المحاولة.", e)
        } catch (e: QuotaExceededException) {
            Log.e(TAG, "Gemini quota exceeded", e)
            throw IllegalStateException("تم بلوغ الحصة المسموحة أو يلزم تفعيل خطة Blaze لنموذج الصور في مشروع Firebase.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI worksheet cleaning failed", e)
            throw IllegalStateException(e.localizedMessage ?: "تعذّر تنظيف الصورة عبر Gemini AI.", e)
        }
    }

    companion object {
        private const val CLEAN_WORKSHEET_PROMPT =
            "Create a faithful, clean, flat document scan of this worksheet. Preserve every original Arabic word, letter, diacritic, number, table, answer, line and diagram exactly. Do not rewrite, translate, invent, remove or rearrange content. Correct perspective, remove shadows and background, make the paper pure white and the original printing crisp dark black. Keep the full page and all content inside the image. Return only the cleaned image."
    }
}
