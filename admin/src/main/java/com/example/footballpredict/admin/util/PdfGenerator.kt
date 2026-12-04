package com.example.footballpredict.admin.util

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import com.example.footballpredict.admin.LeaderboardRow
import java.io.File
import java.io.FileOutputStream

object PdfGenerator {

    fun generateStandingsPdf(
        context: Context,
        matchweek: Int,
        leaderboard: List<Pair<Int, LeaderboardRow>>,
        firstPrize: String,
        secondPrize: String,
        thirdPrize: String
    ): Uri? {
        return try {
            val pdfDocument = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4 size in points
            val page = pdfDocument.startPage(pageInfo)
            val canvas = page.canvas
            val paint = Paint()

            // Background
            paint.color = Color.WHITE
            canvas.drawRect(0f, 0f, 595f, 842f, paint)

            // Header Banner
            paint.color = Color.parseColor("#0284C7")
            canvas.drawRect(0f, 0f, 595f, 90f, paint)

            paint.color = Color.WHITE
            paint.textSize = 22f
            paint.isFakeBoldText = true
            canvas.drawText("UNBEATEN FOOTBALL PREDICTION", 40f, 40f, paint)

            paint.textSize = 14f
            paint.isFakeBoldText = false
            canvas.drawText("Matchweek $matchweek Official Standings & Leaderboard", 40f, 68f, paint)

            // Prizes Section
            paint.color = Color.parseColor("#F1F5F9")
            canvas.drawRoundRect(40f, 110f, 555f, 160f, 12f, 12f, paint)

            paint.color = Color.parseColor("#0F172A")
            paint.textSize = 13f
            paint.isFakeBoldText = true
            canvas.drawText("🏆 Podium Prizes:", 55f, 132f, paint)

            paint.textSize = 11f
            paint.isFakeBoldText = false
            canvas.drawText("1st: ${firstPrize.ifEmpty { "0" }} Nfk   |   2nd: ${secondPrize.ifEmpty { "0" }} Nfk   |   3rd: ${thirdPrize.ifEmpty { "0" }} Nfk", 55f, 150f, paint)

            // Table Headers
            var startY = 195f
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

            // Table Rows
            startY += 26f
            paint.isFakeBoldText = false
            paint.textSize = 12f

            leaderboard.take(20).forEach { (rank, row) ->
                if (startY > 780f) return@forEach

                paint.color = Color.parseColor("#0F172A")
                canvas.drawText("#$rank", 40f, startY, paint)
                canvas.drawText("@${row.username}", 100f, startY, paint)
                canvas.drawText("${row.exact}", 320f, startY, paint)
                canvas.drawText("${row.margin}", 370f, startY, paint)
                canvas.drawText("${row.outcome}", 420f, startY, paint)

                paint.isFakeBoldText = true
                paint.color = Color.parseColor("#0284C7")
                canvas.drawText("${row.points} Pts", 480f, startY, paint)

                paint.isFakeBoldText = false
                paint.color = Color.parseColor("#E2E8F0")
                canvas.drawLine(40f, startY + 8f, 555f, startY + 8f, paint)

                startY += 26f
            }

            pdfDocument.finishPage(page)

            val rootDir = File(Environment.getExternalStorageDirectory(), "FootballPredict")
            if (!rootDir.exists()) rootDir.mkdirs()

            val pdfFile = File(context.cacheDir, "Matchweek_${matchweek}_Standings.pdf")
            val outputStream = FileOutputStream(pdfFile)
            pdfDocument.writeTo(outputStream)
            pdfDocument.close()
            outputStream.close()

            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
