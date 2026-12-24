package com.classmate.app.export

import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

data class ExportConfig(
    val title: String,
    val subject: String,
    val institutionName: String? = null,
    val watermarkEnabled: Boolean = true,
    val pageNumber: Int = 1
)

object NotePdfExporter {

    fun exportPageToPdf(context: Context, bodyText: String, config: ExportConfig): File {
        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842

        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, config.pageNumber).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        canvas.drawColor(Color.WHITE)

        if (config.watermarkEnabled && !config.institutionName.isNullOrBlank()) {
            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(22, 15, 23, 42)
                textSize = 44f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.save()
            canvas.rotate(-32f, pageWidth / 2f, pageHeight / 2f)
            canvas.drawText(config.institutionName, pageWidth / 2f, pageHeight / 2f, wmPaint)
            canvas.restore()
        }

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 116, 139)
            textSize = 11f
        }

        canvas.drawText(config.title, 40f, 56f, headerPaint)
        canvas.drawText("Subject: ${config.subject}", 40f, 76f, metaPaint)

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            textSize = 13.5f
        }
        val layout = StaticLayout.Builder
            .obtain(bodyText, 0, bodyText.length, textPaint, pageWidth - 80)
            .setLineSpacing(6f, 1.15f)
            .build()

        canvas.save()
        canvas.translate(40f, 102f)
        layout.draw(canvas)
        canvas.restore()

        document.finishPage(page)

        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(outDir, "ClassMate_Note_p${config.pageNumber}.pdf")
        FileOutputStream(outFile).use { document.writeTo(it) }
        document.close()
        return outFile
    }

    fun sharePdf(context: Context, pdfFile: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share ClassMate! PDF"))
    }
}
