package com.skytouch.files

import android.content.ContentValues
import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.provider.MediaStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PdfCreator(private val context: Context) {
    fun create(title: String, body: String): String {
        require(body.isNotBlank() && body.length <= 18000) { "PDF text is empty or too long." }
        val document = PdfDocument()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12f }
        val pageWidth = 595
        val pageHeight = 842
        val margin = 42f
        val lineHeight = 18f
        val lines = mutableListOf<String>()
        (title + "\n\n" + body).lines().forEach { paragraph ->
            if (paragraph.isBlank()) { lines += ""; return@forEach }
            var line = ""
            paragraph.split(Regex("\\s+")).forEach { word ->
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (paint.measureText(candidate) > pageWidth - margin * 2 && line.isNotEmpty()) {
                    lines += line
                    line = word
                } else line = candidate
            }
            if (line.isNotEmpty()) lines += line
        }
        var pageNumber = 1
        var index = 0
        while (index < lines.size) {
            val page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            var y = margin
            while (index < lines.size && y < pageHeight - margin) {
                page.canvas.drawText(lines[index].take(100), margin, y, paint)
                y += lineHeight
                index++
            }
            document.finishPage(page)
            pageNumber++
        }
        val resolver = context.contentResolver
        val name = "SkyTouch_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.pdf"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: run { document.close(); error("Could not create PDF in Downloads.") }
        try {
            resolver.openOutputStream(uri)?.use { document.writeTo(it) } ?: error("Could not open PDF output.")
            if (Build.VERSION.SDK_INT >= 29) {
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        } finally { document.close() }
        return name
    }
}