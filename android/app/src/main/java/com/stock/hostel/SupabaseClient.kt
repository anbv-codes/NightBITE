package com.stock.hostel

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class SupabaseClient(context: Context) {
    companion object {
        private const val SUPABASE_URL = "https://uqamaphircxrxptbmbhr.supabase.co"
        private const val SUPABASE_KEY = "sb_publishable_EDUNSKOLBsr6WHHcxQ7big_QcTm_Qid"
        private const val PREFS_NAME = "hostel_stock_auth"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_EMAIL = "email"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var accessToken: String?
        get() = prefs.getString(KEY_ACCESS_TOKEN, null)
        private set(value) = prefs.edit().putString(KEY_ACCESS_TOKEN, value).apply()

    private var refreshToken: String?
        get() = prefs.getString(KEY_REFRESH_TOKEN, null)
        set(value) = prefs.edit().putString(KEY_REFRESH_TOKEN, value).apply()

    var userEmail: String?
        get() = prefs.getString(KEY_EMAIL, null)
        private set(value) = prefs.edit().putString(KEY_EMAIL, value).apply()

    val isSignedIn: Boolean
        get() = !accessToken.isNullOrBlank()

    fun signOut() {
        prefs.edit().clear().apply()
    }

    suspend fun signIn(email: String, password: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().apply {
                put("email", email.trim())
                put("password", password)
            }
            val (code, response) = request(
                method = "POST",
                path = "/auth/v1/token?grant_type=password",
                body = body.toString(),
                useUserToken = false
            )
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(response).optString("msg", response) }.getOrDefault(response)
                error("Sign in failed ($code): $msg")
            }
            val json = JSONObject(response)
            accessToken = json.getString("access_token")
            refreshToken = json.optString("refresh_token")
            userEmail = email.trim()
        }
    }

    private fun tryRefreshToken(): Boolean {
        val rt = refreshToken ?: return false
        val body = JSONObject().apply { put("refresh_token", rt) }
        val (code, response) = request(
            method = "POST",
            path = "/auth/v1/token?grant_type=refresh_token",
            body = body.toString(),
            useUserToken = false
        )
        if (code !in 200..299) return false
        val json = JSONObject(response)
        accessToken = json.getString("access_token")
        refreshToken = json.optString("refresh_token", rt)
        return true
    }

    suspend fun fetchSnacks(): Result<List<Snack>> = withContext(Dispatchers.IO) {
        runCatching {
            val (code, response) = authedRequest(
                method = "GET",
                path = "/rest/v1/snacks?select=id,name,category,quantity,buy_price,sell_price,mrp,image_url&order=name.asc"
            )
            if (code !in 200..299) error("Failed to load snacks ($code): $response")
            val array = JSONArray(response)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val img = obj.optString("image_url", "").takeIf { it.isNotBlank() && it != "null" }
                    add(
                        Snack(
                            id = obj.getLong("id"),
                            name = obj.getString("name"),
                            category = obj.optString("category", "Snacks"),
                            quantity = obj.getInt("quantity"),
                            buyPrice = obj.getDouble("buy_price"),
                            sellPrice = obj.getDouble("sell_price"),
                            mrp = obj.getDouble("mrp"),
                            imageUrl = img
                        )
                    )
                }
            }
        }
    }

    suspend fun addSnack(snack: Snack): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val body = snack.toJson()
            val (code, response) = authedRequest(
                method = "POST",
                path = "/rest/v1/snacks",
                body = body.toString()
            )
            if (code !in 200..299) error("Failed to add snack ($code): $response")
        }
    }

    suspend fun updateSnack(snack: Snack): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val body = snack.toJson().apply {
                put("updated_at", java.time.Instant.now().toString())
            }
            val (code, response) = authedRequest(
                method = "PATCH",
                path = "/rest/v1/snacks?id=eq.${snack.id}",
                body = body.toString()
            )
            if (code !in 200..299) error("Failed to update snack ($code): $response")
        }
    }

    suspend fun recordSale(snack: Snack, soldQty: Int = 1): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().apply {
                put("snack_id", snack.id)
                put("snack_name", snack.name)
                put("quantity", soldQty)
                put("buy_price", snack.buyPrice)
                put("sell_price", snack.sellPrice)
            }
            val (code, response) = authedRequest(
                method = "POST",
                path = "/rest/v1/sales",
                body = body.toString()
            )
            if (code !in 200..299) error("Failed to record sale ($code): $response")
        }
    }

    suspend fun deleteSnack(id: Long): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val (code, response) = authedRequest(
                method = "DELETE",
                path = "/rest/v1/snacks?id=eq.$id"
            )
            if (code !in 200..299) error("Failed to delete snack ($code): $response")
        }
    }

    private fun authedRequest(
        method: String,
        path: String,
        body: String? = null
    ): Pair<Int, String> {
        val result = request(method, path, body, useUserToken = true)
        if (result.first == 401 && tryRefreshToken()) {
            return request(method, path, body, useUserToken = true)
        }
        return result
    }

    private fun request(
        method: String,
        path: String,
        body: String? = null,
        useUserToken: Boolean = true
    ): Pair<Int, String> {
        val conn = (URL("$SUPABASE_URL$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("apikey", SUPABASE_KEY)
            if (useUserToken && !accessToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $accessToken")
            }
            setRequestProperty("Content-Type", "application/json")
            if (method == "POST" || method == "PATCH") {
                setRequestProperty("Prefer", "return=minimal")
                doOutput = true
            }
        }

        if (body != null && conn.doOutput) {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
        }

        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        return code to text
    }

    suspend fun searchOpenFoodFactsImage(query: String): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = java.net.URLEncoder.encode(query.trim(), "UTF-8")
            val url = "https://world.openfoodfacts.org/cgi/search.pl?search_terms=$encoded&search_simple=1&action=process&json=1&page_size=5&fields=image_front_small_url,image_url"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
            }
            val code = conn.responseCode
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            if (code !in 200..299) error("Search failed ($code)")
            val products = JSONObject(text).optJSONArray("products") ?: return@runCatching null
            for (i in 0 until products.length()) {
                val p = products.getJSONObject(i)
                val img = p.optString("image_url").ifBlank { p.optString("image_front_small_url") }
                if (img.isNotBlank()) return@runCatching img
            }
            null
        }
    }

    suspend fun uploadSnackImage(bytes: ByteArray, mimeType: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val ext = when {
                mimeType.contains("png") -> "png"
                mimeType.contains("webp") -> "webp"
                else -> "jpg"
            }
            val fileName = "${System.currentTimeMillis()}.$ext"
            val token = accessToken ?: error("Not signed in")
            val conn = (URL("$SUPABASE_URL/storage/v1/object/snack-images/$fileName").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("apikey", SUPABASE_KEY)
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", mimeType)
                doOutput = true
            }
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            val err = if (code !in 200..299) conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty() else ""
            conn.disconnect()
            if (code !in 200..299) error("Upload failed ($code): $err")
            "$SUPABASE_URL/storage/v1/object/public/snack-images/$fileName"
        }
    }

    private fun Snack.toJson(): JSONObject = JSONObject().apply {
        put("name", name.trim())
        put("category", category.trim().ifEmpty { "Snacks" })
        put("quantity", quantity.coerceAtLeast(0))
        put("buy_price", buyPrice)
        put("sell_price", sellPrice)
        put("mrp", mrp)
        put("image_url", imageUrl?.trim()?.takeIf { it.isNotEmpty() } ?: JSONObject.NULL)
    }
}
