package com.example.footballpredict.util

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import com.example.footballpredict.data.db.ParticipantPredictionEntity
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream

object AllPicksPdfGenerator {

    fun generateAllPicksPdf(
        context: Context,
        matchweek: Int,
        predictions: List<ParticipantPredictionEntity>
    ): Uri? {
        return try {
            val pdfDocument = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4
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
            paint.textSize = 20f
            paint.isFakeBoldText = true
            canvas.drawText("UNBEATEN FOOTBALL PREDICTION", 40f, 40f, paint)

            paint.textSize = 13f
            paint.isFakeBoldText = false
            canvas.drawText("Gameweek $matchweek All Participant Predictions (${predictions.size} Players)", 40f, 68f, paint)

            var startY = 120f

            predictions.forEach { pred ->
                if (startY > 760f) return@forEach

                // Participant Header
                paint.color = Color.parseColor("#F1F5F9")
                canvas.drawRoundRect(40f, startY, 555f, startY + 28f, 8f, 8f, paint)

                paint.color = Color.parseColor("#0284C7")
                paint.textSize = 12f
                paint.isFakeBoldText = true
                canvas.drawText("@${pred.username}", 55f, startY + 18f, paint)

                paint.color = Color.parseColor("#64748B")
                paint.textSize = 10f
                paint.isFakeBoldText = false
                canvas.drawText("ID: ${pred.deviceId}", 380f, startY + 18f, paint)

                startY += 36f

                try {
                    val arr = JSONArray(pred.predictionsJson)
                    for (i in 0 until arr.length()) {
                        if (startY > 780f) break
                        val obj = arr.getJSONObject(i)
                        val home = obj.optString("home", "Home")
                        val away = obj.optString("away", "Away")
                        val hScore = obj.optInt("homeScore", 0)
                        val aScore = obj.optInt("awayScore", 0)

                        paint.color = Color.parseColor("#0F172A")
                        paint.textSize = 11f
                        canvas.drawText("$home vs $away", 60f, startY, paint)

                        paint.color = Color.parseColor("#00C853")
                        paint.isFakeBoldText = true
                        canvas.drawText("$hScore - $aScore", 480f, startY, paint)
                        paint.isFakeBoldText = false

                        startY += 18f
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }

                startY += 12f
            }

            pdfDocument.finishPage(page)

            val pdfFile = File(context.cacheDir, "Gameweek_${matchweek}_All_Picks.pdf")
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
