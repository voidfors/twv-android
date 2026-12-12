package com.twv.viewers

import kotlinx.coroutines.flow.Flow

/** Откуда зритель попал в список: из GQL-списка чаттеров или по сообщению в чате. */
enum class Source { LIST, CHAT }

/** Зритель одного канала. Поля повторяют запись viewersMap из background.js расширения. */
data class Viewer(
    val login: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val followers: Int? = null,
    val createdAt: String? = null,
    val source: Source = Source.LIST,
    val channel: String,
    val firstSeen: Long,
    val channelSince: Long,
    val lastSeen: Long,
    val lastChatAt: Long? = null,
    val msgCount: Int = 0,
    val missedPasses: Int = 0,
    val initialScan: Boolean = false,
    val moved: Boolean = false
)

data class StreamItem(
    val login: String,
    val displayName: String,
    val avatarUrl: String?,
    val title: String,
    val game: String?,
    val viewers: Int,
    val previewUrl: String?,
    /** Заполняется только если запрос просил фолловеров (вкладка с лимитом по фолловерам). */
    val followers: Int? = null
)

data class Meta(
    val displayName: String,
    val avatarUrl: String?,
    val createdAt: String?,
    val followers: Int?
)

data class CachedMeta(val meta: Meta, val updatedAt: Long)

/** Один ответ CommunityTab. logins — без ботов/стримера; excluded — исключённые, реально встреченные. */
data class ChatterSample(
    val logins: List<String>,
    val count: Int,
    val bots: List<String> = emptyList(),
    val excluded: List<String> = emptyList()
) {
    companion object { val EMPTY = ChatterSample(emptyList(), 0) }
}

data class ChatMessage(
    val nick: String,
    val displayName: String?,
    val roomId: String?,
    val sourceRoomId: String?,
    val text: String = ""
)

/** Сообщение зрителя из журнала (за время отслеживания). */
data class LoggedMessage(val channel: String, val text: String, val ts: Long)

interface MessageLog {
    suspend fun add(login: String, channel: String, text: String, ts: Long)
    /** Сообщения зрителя, новые первыми. */
    suspend fun history(login: String): List<LoggedMessage>
    /** Журнал живёт только пока канал отслеживается: при выходе/удалении канала очищается. */
    suspend fun clearChannel(channel: String)
    suspend fun clearAll()
}

data class Streamer(val login: String, val displayName: String, val avatarUrl: String?)
/**
 * Фильтр списка стримов. Пустое множество/список/null = без ограничения.
 * Язык и теги уходят на сервер (options в streams(...)); лимиты онлайна и фолловеров
 * применяются на клиенте, потому что Twitch не умеет фильтровать по диапазону.
 */
data class StreamFilter(
    val languages: Set<String> = emptySet(),
    val tags: List<String> = emptyList(),
    val minViewers: Int? = null,
    val maxViewers: Int? = null,
    val minFollowers: Int? = null,
    val maxFollowers: Int? = null
) {
    val needsFollowers: Boolean get() = minFollowers != null || maxFollowers != null
    /** Есть клиентские лимиты: список придётся просматривать глубже одной страницы. */
    val hasLimits: Boolean get() = minViewers != null || maxViewers != null || needsFollowers
    val isEmpty: Boolean get() = languages.isEmpty() && tags.isEmpty() && !hasLimits

    fun acceptsViewers(v: Int): Boolean =
        (minViewers == null || v >= minViewers) && (maxViewers == null || v <= maxViewers)

    /** Неизвестное число фолловеров при заданном лимите считается «не подходит». */
    fun acceptsFollowers(f: Int?): Boolean {
        if (!needsFollowers) return true
        if (f == null) return false
        return (minFollowers == null || f >= minFollowers) && (maxFollowers == null || f <= maxFollowers)
    }

    fun accepts(s: StreamItem): Boolean = acceptsViewers(s.viewers) && acceptsFollowers(s.followers)
}

/** Своя вкладка главной страницы (создаётся в настройках). */
data class StreamTab(
    val id: String,
    val name: String,
    val tags: List<String> = emptyList(),
    val minViewers: Int? = null,
    val maxViewers: Int? = null,
    val minFollowers: Int? = null,
    val maxFollowers: Int? = null
) {
    fun toFilter(languages: Set<String>) = StreamFilter(languages, tags, minViewers, maxViewers, minFollowers, maxFollowers)
}

data class Page<T>(val items: List<T>, val nextCursor: String?)

/** GQL, который реально есть в расширении: CommunityTab и GetChannelMeta. */
interface TwitchGql {
    suspend fun fetchChattersSample(login: String): ChatterSample
    /** Нет в Map = не удалось получить. */
    suspend fun fetchMetaBatch(logins: List<String>): Map<String, Meta>
}

/** Список стримов и поиск. В расширении этих запросов нет — отдельная задача B2. */
interface StreamsApi {
    suspend fun fetchStreams(cursor: String?, query: String?, filter: StreamFilter = StreamFilter()): Page<StreamItem>
    /** Из переданных логинов — только те, кто сейчас в эфире (одним запросом). */
    suspend fun fetchLiveChannels(logins: List<String>): List<StreamItem>
}

interface IrcClient {
    /** Анонимное чтение чата, с переподключением. Отмена Flow закрывает сокет. */
    fun messages(login: String): Flow<ChatMessage>
}

interface MetaCache {
    suspend fun get(login: String): CachedMeta?
    suspend fun put(login: String, meta: Meta, updatedAt: Long)
}
