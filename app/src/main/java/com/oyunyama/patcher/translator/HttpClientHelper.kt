package com.oyunyama.patcher.translator

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

class TranslationException(message: String, cause: Throwable? = null) : Exception(message, cause)

object HttpClientHelper {

    fun get(url: String, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 15000): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", "OyunYama/1.0")
            setRequestProperty("Accept", "application/json, text/plain, */*")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return readResponse(conn)
    }

    fun postJson(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
        timeoutMs: Int = 30000
    ): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "OyunYama/1.0")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { writer ->
            writer.write(body)
            writer.flush()
        }
        return readResponse(conn)
    }

    private fun readResponse(conn: HttpURLConnection): String {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.let {
            BufferedReader(InputStreamReader(it, StandardCharsets.UTF_8)).use { reader ->
                reader.readText()
            }
        }.orEmpty()
        conn.disconnect()

        if (code !in 200..299) {
            val detail = text.take(220).replace("\n", " ").trim()
            val friendly = when (code) {
                401, 403 -> "API anahtarı geçersiz veya yetkisiz (HTTP $code)"
                429 -> "İstek sınırı aşıldı, biraz bekleyip tekrar deneyin (HTTP 429)"
                in 500..599 -> "Çeviri sunucusu geçici olarak yanıt veremiyor (HTTP $code)"
                else -> "Çeviri hatası (HTTP $code)"
            }
            throw TranslationException(if (detail.isNotEmpty()) "$friendly: $detail" else friendly)
        }
        return text
    }
}
