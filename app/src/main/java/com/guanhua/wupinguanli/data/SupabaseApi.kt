package com.guanhua.wupinguanli.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString

object SupabaseApi {
    @PublishedApi internal val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    inline fun <reified T> parseBody(body: String): T = json.decodeFromString(body)

    inline fun <reified T> toJson(value: T): String = json.encodeToString(value)
}
