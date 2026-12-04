package com.example.footballpredict.admin.util

import android.util.Base64
import org.json.JSONObject
import java.io.File

object FncFileCodec {
    fun writeFncFile(file: File, jsonObject: JSONObject) {
        val rawJson = jsonObject.toString()
        val encoded = Base64.encodeToString(rawJson.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        file.writeText(encoded)
    }

    fun readFncFile(file: File): JSONObject {
        val text = file.readText().trim()
        val decodedBytes = try {
            Base64.decode(text, Base64.DEFAULT)
        } catch (e: Exception) {
            text.toByteArray(Charsets.UTF_8)
        }
        val rawJson = String(decodedBytes, Charsets.UTF_8)
        return JSONObject(rawJson)
    }

    fun decodeFncString(content: String): JSONObject {
        val trimmed = content.trim()
        if (trimmed.startsWith("{")) {
            return JSONObject(trimmed)
        }
        val decodedBytes = try {
            Base64.decode(trimmed, Base64.DEFAULT)
        } catch (e: Exception) {
            trimmed.toByteArray(Charsets.UTF_8)
        }
        val rawJson = String(decodedBytes, Charsets.UTF_8)
        return JSONObject(rawJson)
    }
}
