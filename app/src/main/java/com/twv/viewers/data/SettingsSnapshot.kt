package com.twv.viewers.data

import com.twv.viewers.StreamTab
import org.json.JSONArray
import org.json.JSONObject

/**
 * Всё, что синхронизируется с Google Drive: настройки и избранные (зрители и каналы).
 * Недавние каналы и сам переключатель синхронизации остаются только на устройстве.
 * [updatedAt] — время последнего локального изменения (мс), по нему выбирается более новая копия.
 */
data class SettingsSnapshot(
    val favorites: Set<String> = emptySet(),
    val favoriteChannels: Set<String> = emptySet(),
    val chatEnabled: Boolean = true,
    val notifyFavorites: Boolean = false,
    val streamLanguages: Set<String> = emptySet(),
    /** Устарело: общие теги главной. Теперь теги живут во вкладках; поле осталось ради старых копий в облаке. */
    val streamTags: List<String> = emptyList(),
    val showOwner: Boolean = false,
    val streamTabs: List<StreamTab> = emptyList(),
    val updatedAt: Long = 0L
) {
    fun toJson(): String = JSONObject().apply {
        put("v", 1)
        put("updatedAt", updatedAt)
        put("favorites", JSONArray(favorites.sorted()))
        put("favoriteChannels", JSONArray(favoriteChannels.sorted()))
        put("chatEnabled", chatEnabled)
        put("notifyFavorites", notifyFavorites)
        put("streamLanguages", JSONArray(streamLanguages.sorted()))
        put("streamTags", JSONArray(streamTags))
        put("showOwner", showOwner)
        put("streamTabs", StreamTabs.toJsonArray(streamTabs))
    }.toString()

    companion object {
        /** null, если текст не разобрался (повреждённый файл). */
        fun fromJson(text: String): SettingsSnapshot? = runCatching {
            val o = JSONObject(text)
            fun strings(key: String): List<String> {
                val a = o.optJSONArray(key) ?: return emptyList()
                return (0 until a.length()).map { a.getString(it) }
            }
            SettingsSnapshot(
                favorites = strings("favorites").toSet(),
                favoriteChannels = strings("favoriteChannels").toSet(),
                chatEnabled = o.optBoolean("chatEnabled", true),
                notifyFavorites = o.optBoolean("notifyFavorites", false),
                streamLanguages = strings("streamLanguages").toSet(),
                streamTags = strings("streamTags"),
                showOwner = o.optBoolean("showOwner", false),
                streamTabs = StreamTabs.fromJsonArray(o.optJSONArray("streamTabs")),
                updatedAt = o.optLong("updatedAt", 0L)
            )
        }.getOrNull()
    }
}

enum class SyncAction { NONE, PUSH, PULL }

/** Побеждает более новая копия (по updatedAt). Нет копии в облаке — загружаем свою. */
fun decideSync(local: SettingsSnapshot, remote: SettingsSnapshot?): SyncAction = when {
    remote == null -> SyncAction.PUSH
    remote.updatedAt > local.updatedAt -> SyncAction.PULL
    remote.updatedAt < local.updatedAt -> SyncAction.PUSH
    else -> SyncAction.NONE
}

/** Сохранение вкладок главной в JSON (и в DataStore, и в облачной копии). */
object StreamTabs {
    const val LEGACY_TAGS_ID = "legacy-tags"

    fun toJsonArray(tabs: List<StreamTab>): JSONArray = JSONArray().also { arr ->
        tabs.forEach { t ->
            arr.put(JSONObject().apply {
                put("id", t.id)
                put("name", t.name)
                put("tags", JSONArray(t.tags))
                t.minViewers?.let { put("minViewers", it) }
                t.maxViewers?.let { put("maxViewers", it) }
                t.minFollowers?.let { put("minFollowers", it) }
                t.maxFollowers?.let { put("maxFollowers", it) }
            })
        }
    }

    fun fromJsonArray(arr: JSONArray?): List<StreamTab> {
        if (arr == null) return emptyList()
        val out = ArrayList<StreamTab>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "")
            val name = o.optString("name", "")
            if (id.isEmpty() || name.isBlank()) continue
            val tagsArr = o.optJSONArray("tags")
            val tags = if (tagsArr == null) emptyList() else (0 until tagsArr.length()).map { tagsArr.getString(it) }
            fun num(k: String): Int? = if (o.has(k) && !o.isNull(k)) o.optInt(k) else null
            out.add(StreamTab(id, name, tags, num("minViewers"), num("maxViewers"), num("minFollowers"), num("maxFollowers")))
        }
        return out
    }

    fun encode(tabs: List<StreamTab>): String = toJsonArray(tabs).toString()

    fun decode(text: String?): List<StreamTab> =
        if (text.isNullOrBlank()) emptyList() else runCatching { fromJsonArray(JSONArray(text)) }.getOrDefault(emptyList())

    /**
     * Прежние общие теги главной превращаем во вкладку «Теги», чтобы фильтр не пропал.
     * Возвращает (вкладки, оставшиеся общие теги).
     */
    fun migrateLegacyTags(tabs: List<StreamTab>, tags: List<String>): Pair<List<StreamTab>, List<String>> {
        if (tags.isEmpty()) return tabs to tags
        if (tabs.any { it.id == LEGACY_TAGS_ID }) return tabs to emptyList()
        return (tabs + StreamTab(id = LEGACY_TAGS_ID, name = "Теги", tags = tags)) to emptyList()
    }
}
