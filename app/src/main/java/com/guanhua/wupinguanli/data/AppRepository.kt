package com.guanhua.wupinguanli.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.io.IOException

class AppRepository(
    private val supabaseUrl: String,
    private val anonKey: String,
    private val householdId: String
) {
    private val client = OkHttpClient()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val restUrl get() = "$supabaseUrl/rest/v1"

    private fun authHeaders(): Map<String, String> = mapOf(
        "apikey" to anonKey,
        "Authorization" to "Bearer $anonKey"
    )

    private val hhFilter get() = "household_id=eq.$householdId"

    // ── ITEMS ──────────────────────────────────────────────

    /** 拉取当前 household 所有未删除物品，携带所属位置名称 */
    suspend fun fetchItems(): Result<List<Item>> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$restUrl/items?$hhFilter&select=*,place:places(name)&deleted_at=is.null&order=created_at.desc")
                .apply { authHeaders().forEach { (k, v) -> header(k, v) } }
                .build()
            execList(request)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** 添加物品（带 household_id） */
    suspend fun addItem(placeId: String, name: String, quantity: String?, note: String?): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val body = SupabaseApi.toJson(
                mapOf(
                    "household_id" to householdId,
                    "place_id" to placeId,
                    "name" to name,
                    "quantity" to quantity,
                    "note" to note
                )
            )
            val request = Request.Builder()
                .url("$restUrl/items")
                .post(body.toRequestBody(jsonMediaType))
                .header("Prefer", "return=minimal")
                .apply { authHeaders().forEach { (k, v) -> header(k, v) } }
                .build()
            execUnit(request)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** 软删除物品（双条件：id + household_id） */
    suspend fun softDeleteItem(itemId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val now = isoNow()
            val body = SupabaseApi.toJson(mapOf("deleted_at" to now))
            val request = Request.Builder()
                .url("$restUrl/items?id=eq.$itemId&$hhFilter")
                .patch(body.toRequestBody(jsonMediaType))
                .header("Prefer", "return=minimal")
                .apply { authHeaders().forEach { (k, v) -> header(k, v) } }
                .build()
            execUnit(request)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ── PLACES ─────────────────────────────────────────────

    /** 根据 slug 查找位置（服务端过滤已删除位置和物品） */
    suspend fun fetchPlaceBySlug(slug: String): Result<PlaceWithItems?> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$restUrl/places?$hhFilter&deleted_at=is.null&slug=eq.$slug&select=*,items(*)&items.deleted_at=is.null&items.order=created_at.desc")
                .apply { authHeaders().forEach { (k, v) -> header(k, v) } }
                .build()
            val list: List<PlaceWithItems> = execListRaw(request)
            Result.success(list.firstOrNull())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** 新建位置（带 household_id） */
    suspend fun createPlace(slug: String, name: String): Result<Place> = withContext(Dispatchers.IO) {
        try {
            val body = SupabaseApi.toJson(
                mapOf(
                    "household_id" to householdId,
                    "slug" to slug,
                    "name" to name
                )
            )
            val request = Request.Builder()
                .url("$restUrl/places")
                .post(body.toRequestBody(jsonMediaType))
                .header("Prefer", "return=representation")
                .apply { authHeaders().forEach { (k, v) -> header(k, v) } }
                .build()
            val response = client.newCall(request).execute()
            if (response.isSuccessful) {
                val list: List<Place> = SupabaseApi.parseBody(response.body?.string() ?: "[]")
                Result.success(list.first())
            } else {
                Result.failure(IOException("创建位置失败: ${response.code}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** 拉取当前 household 所有未删除位置（服务端过滤） */
    suspend fun fetchPlaces(): Result<List<PlaceWithItems>> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$restUrl/places?$hhFilter&deleted_at=is.null&select=*,items(*)&items.deleted_at=is.null&items.order=created_at.desc")
                .apply { authHeaders().forEach { (k, v) -> header(k, v) } }
                .build()
            execList(request)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** 软删除位置及其所有物品 */
    suspend fun softDeletePlace(placeId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val now = isoNow()

            // 1. 软删除该位置下的所有物品
            val itemBody = SupabaseApi.toJson(mapOf("deleted_at" to now))
            val itemRequest = Request.Builder()
                .url("$restUrl/items?place_id=eq.$placeId&$hhFilter")
                .patch(itemBody.toRequestBody(jsonMediaType))
                .header("Prefer", "return=minimal")
                .apply { authHeaders().forEach { (k, v) -> header(k, v) } }
                .build()
            val itemResponse = client.newCall(itemRequest).execute()

            // 2. 软删除位置本身，同时释放 slug 供后续复用
            val slugSuffix = now.replace(":", "").replace("-", "").replace("T", "_").substring(0, 15)
            val placeBody = SupabaseApi.toJson(
                mapOf(
                    "deleted_at" to now,
                    "slug" to "_deleted_${slugSuffix}"
                )
            )
            val placeRequest = Request.Builder()
                .url("$restUrl/places?id=eq.$placeId&$hhFilter")
                .patch(placeBody.toRequestBody(jsonMediaType))
                .header("Prefer", "return=minimal")
                .apply { authHeaders().forEach { (k, v) -> header(k, v) } }
                .build()
            val placeResponse = client.newCall(placeRequest).execute()

            if (itemResponse.isSuccessful && placeResponse.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(IOException("删除位置失败"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ── helpers ────────────────────────────────────────────

    private suspend inline fun <reified T> execList(request: Request): Result<List<T>> {
        val response = client.newCall(request).execute()
        return if (response.isSuccessful) {
            Result.success(SupabaseApi.parseBody(response.body?.string() ?: "[]"))
        } else {
            Result.failure(IOException("请求失败: ${response.code} ${response.message}"))
        }
    }

    private suspend inline fun <reified T> execListRaw(request: Request): List<T> {
        val response = client.newCall(request).execute()
        if (!response.isSuccessful) {
            throw IOException("请求失败: ${response.code} ${response.message}")
        }
        return SupabaseApi.parseBody(response.body?.string() ?: "[]")
    }

    private suspend fun execUnit(request: Request): Result<Unit> {
        val response = client.newCall(request).execute()
        return if (response.isSuccessful) {
            Result.success(Unit)
        } else {
            Result.failure(IOException("请求失败: ${response.code} ${response.message}"))
        }
    }

    companion object {
        private val isoFormat by lazy {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
        }

        fun isoNow(): String = isoFormat.format(Date())
    }
}
