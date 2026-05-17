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

    // ── ITEMS ──────────────────────────────────────────────

    /** 拉取所有未删除的物品，携带所属位置名称 */
    suspend fun fetchItems(): Result<List<Item>> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$restUrl/items?select=*,place:places(name)&deleted_at=is.null&order=created_at.desc")
                .apply { authHeaders().forEach { (k, v) -> header(k, v) } }
                .build()
            execList(request)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** 按位置 ID 拉取该位置下的未删除物品 */
    suspend fun fetchItemsByPlaceId(placeId: String): Result<List<Item>> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$restUrl/items?place_id=eq.$placeId&deleted_at=is.null&order=created_at.desc")
                .apply { authHeaders().forEach { (k, v) -> header(k, v) } }
                .build()
            execList(request)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** 添加物品 */
    suspend fun addItem(placeId: String, name: String, quantity: String?, note: String?): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val body = SupabaseApi.toJson(
                mapOf(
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

    /** 软删除物品（设置 deleted_at 为当前时间） */
    suspend fun softDeleteItem(itemId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val now = isoNow()
            val body = SupabaseApi.toJson(mapOf("deleted_at" to now))
            val request = Request.Builder()
                .url("$restUrl/items?id=eq.$itemId")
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

    /** 根据 slug 查找位置（含未删除物品） */
    suspend fun fetchPlaceBySlug(slug: String): Result<PlaceWithItems?> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$restUrl/places?slug=eq.$slug&select=*,items(*)&items.order=created_at.desc")
                .apply { authHeaders().forEach { (k, v) -> header(k, v) } }
                .build()
            val list: List<PlaceWithItems> = execListRaw(request)
            // 过滤掉已删除物品
            val place = list.firstOrNull()?.copy(
                items = list.firstOrNull()?.items?.filter { it.deleted_at == null } ?: emptyList()
            )
            Result.success(place)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** 新建位置 */
    suspend fun createPlace(slug: String, name: String): Result<Place> = withContext(Dispatchers.IO) {
        try {
            val body = SupabaseApi.toJson(mapOf("slug" to slug, "name" to name))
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

    /** 拉取所有位置（含未删除物品数） */
    suspend fun fetchPlaces(): Result<List<PlaceWithItems>> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$restUrl/places?select=*,items(*)&order=created_at.desc")
                .apply { authHeaders().forEach { (k, v) -> header(k, v) } }
                .build()
            val list: List<PlaceWithItems> = execListRaw(request)
            Result.success(list.map { it.copy(items = it.items.filter { item -> item.deleted_at == null }) })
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
        return if (response.isSuccessful) {
            SupabaseApi.parseBody(response.body?.string() ?: "[]")
        } else emptyList()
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
