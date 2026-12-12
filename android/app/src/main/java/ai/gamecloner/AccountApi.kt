package ai.gamecloner

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal class AccountApi(private val baseUrl: String) {
    fun get(path: String, token: String): JSONObject = request(path, null, token)
    fun post(path: String, body: String, token: String? = null): JSONObject = request(path, body, token)

    private fun request(path: String, body: String?, token: String?): JSONObject {
        val connection = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = if (body == null) "GET" else "POST"
            connectTimeout = 12000
            readTimeout = 12000
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val message = runCatching { JSONObject(response).optString("detail", "HTTP $code") }.getOrDefault("HTTP $code")
                throw IllegalStateException(message)
            }
            return JSONObject(response)
        } finally {
            connection.disconnect()
        }
    }
}
