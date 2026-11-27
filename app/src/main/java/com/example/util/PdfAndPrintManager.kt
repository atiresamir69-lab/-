package com.example.util

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import androidx.core.content.FileProvider
import com.example.data.ScannedPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.min

object PdfAndPrintManager {

    // Standard A4 size in PostScript points (72 dpi): 210mm x 297mm
    private const val A4_WIDTH_PT = 595
    private const val A4_HEIGHT_PT = 842
    private const val MARGIN_PT = 20f // ~7mm margin matching web app

    suspend fun generateA4Pdf(
        context: Context,
        pages: List<ScannedPage>,
    ): File = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) {
            throw IllegalStateException("لا توجد صفحات لإنشاء ملف PDF.")
        }

        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outputFile = File(exportsDir, "cleaned_worksheets_${System.currentTimeMillis()}.pdf")

        val pdfDocument = PdfDocument()
        val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        try {
            pages.forEachIndexed { index, page ->
                val pageInfo = PdfDocument.PageInfo.Builder(
                    A4_WIDTH_PT,
                    A4_HEIGHT_PT,
                    index + 1,
                ).create()
                val pdfPage = pdfDocument.startPage(pageInfo)
                val canvas = pdfPage.canvas
                canvas.drawColor(android.graphics.Color.WHITE)

                val availableW = A4_WIDTH_PT - (MARGIN_PT * 2f)
                val availableH = A4_HEIGHT_PT - (MARGIN_PT * 2f)
                val scale = min(
                    availableW / page.width.coerceAtLeast(1).toFloat(),
                    availableH / page.height.coerceAtLeast(1).toFloat(),
                )
                val drawnW = page.width * scale
                val drawnH = page.height * scale
                val left = (A4_WIDTH_PT - drawnW) / 2f
                val top = (A4_HEIGHT_PT - drawnH) / 2f

                val destRect = RectF(left, top, left + drawnW, top + drawnH)
                canvas.drawBitmap(page.bitmap, null, destRect, drawPaint)

                pdfDocument.finishPage(pdfPage)
            }

            FileOutputStream(outputFile).use { fos ->
                pdfDocument.writeTo(fos)
            }
        } finally {
            pdfDocument.close()
        }

        outputFile
    }

    suspend fun copyFileToUri(
        contentResolver: ContentResolver,
        sourceFile: File,
        destinationUri: Uri,
    ) = withContext(Dispatchers.IO) {
        FileInputStream(sourceFile).use { input ->
            contentResolver.openOutputStream(destinationUri)?.use { output ->
                input.copyTo(output)
            } ?: throw IllegalStateException("تعذر فتح مسار الحفظ المحدد.")
        }
    }

    fun sharePdfFile(context: Context, pdfFile: File, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile,
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun printWorksheetPages(
        context: Context,
        pages: List<ScannedPage>,
        jobName: String,
    ) {
        if (pages.isEmpty()) return
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
            .build()

        printManager.print(
            jobName,
            WorksheetPrintDocumentAdapter(context, pages),
            attributes,
        )
    }
}

private class WorksheetPrintDocumentAdapter(
    private val context: Context,
    private val pages: List<ScannedPage>,
) : PrintDocumentAdapter() {

    private var pdfDocument: PrintedPdfDocument? = null

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        pdfDocument = PrintedPdfDocument(context, newAttributes)

        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }

        val info = PrintDocumentInfo.Builder("تمارين_منظفة.pdf")
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(pages.size)
            .build()

        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pageRanges: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback,
    ) {
        val document = pdfDocument ?: run {
            callback.onWriteFailed("تعذر تهيئة مستند الطباعة.")
            return
        }

        val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        try {
            for (i in pages.indices) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onWriteCancelled()
                    document.close()
                    pdfDocument = null
                    return
                }
                if (!containsPage(pageRanges, i)) continue

                val pdfPage = document.startPage(i)
                val canvas = pdfPage.canvas
                canvas.drawColor(android.graphics.Color.WHITE)

                val pageWidth = pdfPage.info.pageWidth.toFloat()
                val pageHeight = pdfPage.info.pageHeight.toFloat()
                val margin = 20f
                val availableW = (pageWidth - margin * 2f).coerceAtLeast(1f)
                val availableH = (pageHeight - margin * 2f).coerceAtLeast(1f)
                val scanned = pages[i]
                val scale = min(
                    availableW / scanned.width.coerceAtLeast(1).toFloat(),
                    availableH / scanned.height.coerceAtLeast(1).toFloat(),
                )
                val drawnW = scanned.width * scale
                val drawnH = scanned.height * scale
                val left = (pageWidth - drawnW) / 2f
                val top = (pageHeight - drawnH) / 2f

                canvas.drawBitmap(
                    scanned.bitmap,
                    null,
                    RectF(left, top, left + drawnW, top + drawnH),
                    drawPaint,
                )
                document.finishPage(pdfPage)
            }

            FileOutputStream(destination.fileDescriptor).use { fos ->
                document.writeTo(fos)
            }
            callback.onWriteFinished(pageRanges)
        } catch (e: Exception) {
            callback.onWriteFailed(e.localizedMessage ?: "تعذرت كتابة ملف الطباعة.")
        } finally {
            document.close()
            pdfDocument = null
        }
    }

    override fun onFinish() {
        pdfDocument?.close()
        pdfDocument = null
    }

    private fun containsPage(ranges: Array<out PageRange>, pageIndex: Int): Boolean {
        return ranges.any { range ->
            pageIndex >= range.start && pageIndex <= range.end
        }
    }
}
