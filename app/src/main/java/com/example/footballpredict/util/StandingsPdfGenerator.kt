package com.example.footballpredict.util

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.footballpredict.data.db.LeaderboardEntity
import java.io.File
import java.io.FileOutputStream

object StandingsPdfGenerator {

    fun generateStandingsPdf(
        context: Context,
        matchweek: Int,
        rankedLeaderboard: List<Pair<Int, LeaderboardEntity>>
    ): Uri? {
        return try {
            val pdfFile = File(context.cacheDir, "Matchweek_${matchweek}_User_Standings.pdf")
            val nativePdfSucceeded = try {
                val pdfDocument = PdfDocument()
                val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas = page.canvas
                val paint = Paint()

                paint.color = Color.WHITE
                canvas.drawRect(0f, 0f, 595f, 842f, paint)

                paint.color = Color.parseColor("#0284C7")
                canvas.drawRect(0f, 0f, 595f, 90f, paint)

                paint.color = Color.WHITE
                paint.textSize = 20f
                paint.isFakeBoldText = true
                canvas.drawText("UNBEATEN FOOTBALL PREDICTION", 40f, 40f, paint)

                paint.textSize = 13f
                paint.isFakeBoldText = false
                canvas.drawText("Gameweek $matchweek Official Standings (${rankedLeaderboard.size} Players)", 40f, 68f, paint)

                var startY = 125f
                paint.color = Color.parseColor("#334155")
                paint.textSize = 11f
                paint.isFakeBoldText = true
                canvas.drawText("Rank", 40f, startY, paint)
                canvas.drawText("Username", 100f, startY, paint)
                canvas.drawText("EX", 320f, startY, paint)
                canvas.drawText("MG", 370f, startY, paint)
                canvas.drawText("OT", 420f, startY, paint)
                canvas.drawText("Points", 480f, startY, paint)

                paint.color = Color.parseColor("#CBD5E1")
                canvas.drawLine(40f, startY + 6f, 555f, startY + 6f, paint)

                startY += 26f
                paint.isFakeBoldText = false
                paint.textSize = 12f

                rankedLeaderboard.take(25).forEach { (rank, row) ->
                    if (startY > 785f) return@forEach

                    paint.color = Color.parseColor("#0F172A")
                    canvas.drawText("#$rank", 40f, startY, paint)
                    canvas.drawText("@${row.username}", 100f, startY, paint)
                    canvas.drawText("${row.exactScores}", 320f, startY, paint)
                    canvas.drawText("${row.marginScores}", 370f, startY, paint)
                    canvas.drawText("${row.outcomeScores}", 420f, startY, paint)

                    paint.isFakeBoldText = true
                    paint.color = Color.parseColor("#0284C7")
                    canvas.drawText("${row.points} Pts", 480f, startY, paint)

                    paint.isFakeBoldText = false
                    paint.color = Color.parseColor("#E2E8F0")
                    canvas.drawLine(40f, startY + 8f, 555f, startY + 8f, paint)

                    startY += 26f
                }

                pdfDocument.finishPage(page)

                FileOutputStream(pdfFile).use { fos ->
                    pdfDocument.writeTo(fos)
                }
                pdfDocument.close()
                true
            } catch (_: Throwable) {
                false
            }

            if (!nativePdfSucceeded) {
                writeMinimalFallbackPdf(pdfFile, matchweek, rankedLeaderboard)
            }

            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun writeMinimalFallbackPdf(
        file: File,
        matchweek: Int,
        rankedLeaderboard: List<Pair<Int, LeaderboardEntity>>
    ) {
        val lines = buildList {
            add("UNBEATEN FOOTBALL PREDICTION - Gameweek $matchweek Standings")
            add("Rank | Username | EX | MG | OT | Points")
            rankedLeaderboard.take(25).forEach { (rank, row) ->
                add("#$rank | @${row.username} | ${row.exactScores} | ${row.marginScores} | ${row.outcomeScores} | ${row.points} Pts")
            }
        }
        val streamContent = buildString {
            append("BT\n/F1 11 Tf\n40 790 Td\n16 TL\n")
            lines.forEachIndexed { index, line ->
                val escaped = line.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
                if (index == 0) append("($escaped) Tj\n") else append("T* ($escaped) Tj\n")
            }
            append("ET\n")
        }
        val objects = listOf(
            "1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n",
            "2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n",
            "3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >> endobj\n",
            "4 0 obj << /Length ${streamContent.toByteArray(Charsets.US_ASCII).size} >> stream\n$streamContent\nendstream endobj\n",
            "5 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj\n"
        )
        val header = "%PDF-1.4\n"
        val offsets = mutableListOf<Int>()
        val body = StringBuilder(header)
        objects.forEach { obj ->
            offsets.add(body.length)
            body.append(obj)
        }
        val xrefStart = body.length
        body.append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { offset ->
            body.append(String.format("%010d 00000 n \n", offset))
        }
        body.append("trailer << /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefStart\n%%EOF\n")
        file.writeText(body.toString(), Charsets.US_ASCII)
    }
}
