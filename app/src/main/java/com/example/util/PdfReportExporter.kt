package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.example.data.local.LocalProfileEntity
import com.example.data.local.LocalTripEntity

object PdfReportExporter {

    fun writeTripsReportPdf(
        context: Context,
        uri: Uri,
        profile: LocalProfileEntity,
        trips: List<LocalTripEntity>,
        singleTrip: LocalTripEntity? = null
    ): Result<Unit> {
        return try {
            val document = PdfDocument()
            val page = document.startPage(PdfDocument.PageInfo.Builder(TripsReport.WIDTH, TripsReport.HEIGHT, 1).create())
            draw(page.canvas, TripsReport.page(profile, trips, singleTrip))
            document.finishPage(page)

            context.contentResolver.openOutputStream(uri)?.use { out ->
                document.writeTo(out)
            } ?: error("Не удалось открыть поток для сохранения PDF")

            document.close()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal fun draw(canvas: Canvas, page: List<PageMark>) {
        val band = Paint().apply { color = Color.BLACK }
        val line = Paint().apply { color = Color.LTGRAY; strokeWidth = 1f }
        val words = PageStyle.entries.associateWith { style ->
            Paint().apply {
                color = when (style.ink) {
                    PageInk.BLACK -> Color.BLACK
                    PageInk.DARK_GRAY -> Color.DKGRAY
                    PageInk.LIGHT_GRAY -> Color.LTGRAY
                    PageInk.WHITE -> Color.WHITE
                }
                textSize = style.size
                if (style.bold) typeface = Typeface.create(if (style.mono) Typeface.MONOSPACE else Typeface.SANS_SERIF, Typeface.BOLD)
                isAntiAlias = true
            }
        }
        page.forEach { mark ->
            when (mark) {
                is PageMark.Band -> canvas.drawRect(0f, 0f, TripsReport.WIDTH.toFloat(), mark.height, band)
                is PageMark.Line -> canvas.drawLine(mark.fromX, mark.y, mark.toX, mark.y, line)
                is PageMark.Words -> canvas.drawText(mark.text, mark.x, mark.y, words.getValue(mark.style))
            }
        }
    }
}
