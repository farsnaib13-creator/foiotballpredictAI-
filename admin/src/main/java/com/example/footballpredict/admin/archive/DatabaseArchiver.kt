package com.example.footballpredict.admin.archive

import android.content.Context
import android.os.Environment
import com.example.footballpredict.admin.db.AdminDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.zip.GZIPOutputStream

object DatabaseArchiver {

    suspend fun archiveGameweekData(context: Context, matchweek: Int, dao: AdminDao): File? {
        return withContext(Dispatchers.IO) {
            try {
                // Root storage directory named after the app: "FootballPredict"
                val rootDir = File(Environment.getExternalStorageDirectory(), "FootballPredict/Archives")
                if (!rootDir.exists()) {
                    rootDir.mkdirs()
                }

                val results = dao.getMatchResultsForMatchweek(matchweek).first()
                val predictions = dao.getPredictionsForMatchweek(matchweek).first()

                val resultsJsonArray = JSONArray()
                results.forEach { r ->
                    resultsJsonArray.put(JSONObject().apply {
                        put("fixtureId", r.fixtureId)
                        put("matchweek", r.matchweek)
                        put("homeScore", r.homeScore)
                        put("awayScore", r.awayScore)
                    })
                }

                val predictionsJsonArray = JSONArray()
                predictions.forEach { p ->
                    predictionsJsonArray.put(JSONObject().apply {
                        put("username", p.username)
                        put("deviceId", p.deviceId)
                        put("matchweek", p.matchweek)
                        put("predictionsJson", p.predictionsJson)
                        put("submittedAtTimestamp", p.submittedAtTimestamp)
                    })
                }

                val archivePayload = JSONObject().apply {
                    put("type", "FP_GAMEWEEK_ARCHIVE")
                    put("matchweek", matchweek)
                    put("archivedAt", System.currentTimeMillis())
                    put("results", resultsJsonArray)
                    put("predictions", predictionsJsonArray)
                }

                val archiveFile = File(rootDir, "GW${matchweek}_Archive.json.gz")
                FileOutputStream(archiveFile).use { fos ->
                    GZIPOutputStream(fos).use { gzos ->
                        gzos.write(archivePayload.toString().toByteArray(Charsets.UTF_8))
                    }
                }

                archiveFile
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }
    }
}
