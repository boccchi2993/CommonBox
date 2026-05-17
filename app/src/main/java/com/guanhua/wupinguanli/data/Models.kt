package com.guanhua.wupinguanli.data

import kotlinx.serialization.Serializable

@Serializable
data class Place(
    val id: String = "",
    val household_id: String = "",
    val slug: String = "",
    val name: String = "",
    val deleted_at: String? = null,
    val created_at: String = ""
)

@Serializable
data class Item(
    val id: String = "",
    val household_id: String = "",
    val place_id: String = "",
    val name: String = "",
    val quantity: String? = null,
    val note: String? = null,
    val deleted_at: String? = null,
    val created_at: String = "",
    val updated_at: String = "",
    // 嵌套的 place 信息（通过 PostgREST select=place:places(name) 获取）
    val place: PlaceRef? = null
)

@Serializable
data class PlaceRef(
    val name: String = ""
)

@Serializable
data class PlaceWithItems(
    val id: String = "",
    val household_id: String = "",
    val slug: String = "",
    val name: String = "",
    val created_at: String = "",
    val items: List<Item> = emptyList()
)
