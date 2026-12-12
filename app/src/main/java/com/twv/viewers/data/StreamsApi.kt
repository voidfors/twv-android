package com.twv.viewers.data

import com.twv.viewers.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * B2: список стримов и поиск. В расширении таких запросов нет, поэтому ВСЕ непроверенные
 * GQL-запросы лежат только в этом файле. Формы ответов выведены из знаний о схеме Twitch GQL
 * и не сверялись с живым ответом: проверка — один раз на устройстве при первом запуске.
 * Любая ошибка выбрасывается как [StreamsException] с понятным текстом для экрана.
 */
class StreamsException(message: String, cause: Throwable? = null) : IOException(message, cause)

class GqlStreamsApi(
    private val http: OkHttpClient = OkHttpClient(),
    private val url: String = GQL_URL,
    private val pageSize: Int = 10
) : StreamsApi {

    private val json = "application/json".toMediaType()

    override suspend fun fetchStreams(cursor: String?, query: String?, filter: StreamFilter): Page<StreamItem> {
        val q = query.orEmpty().trim().removePrefix("@").lowercase()
        return try {
            if (q.isEmpty()) topStreams(cursor, filter) else searchByLogin(q)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: StreamsException) {
            throw e
        } catch (e: Exception) {
            throw StreamsException(e.message ?: e.javaClass.simpleName, e)
        }
    }

    override suspend fun fetchLiveChannels(logins: List<String>): List<StreamItem> {
        val clean = logins.map { it.trim().removePrefix("@").lowercase() }.filter { it.isNotEmpty() }.distinct().take(40)
        if (clean.isEmpty()) return emptyList()
        // Пачками по 10: один тяжёлый запрос с десятками алиасов мог целиком отклоняться Twitch.
        // Сбой отдельной пачки не прячем: если не удалась ни одна — ошибка, иначе отдаём найденное.
        val out = ArrayList<StreamItem>()
        var ok = 0
        var failure: Exception? = null
        for (chunk in clean.chunked(LIVE_CHUNK)) {
            try {
                out.addAll(liveByLogins(chunk)); ok++
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e
            }
        }
        if (ok == 0 && failure != null) {
            throw if (failure is StreamsException) failure
            else StreamsException(failure.message ?: failure.javaClass.simpleName, failure)
        }
        return out
    }

    /** Один запрос с алиасами u0, u1, … — по user(login:) на каждый канал. */
    private suspend fun liveByLogins(logins: List<String>): List<StreamItem> {
        val decl = logins.indices.joinToString(", ") { "\$l$it: String!" }
        val body = logins.indices.joinToString("\n") { "  u$it: user(login: \$l$it) { $USER_FIELDS }" }
        val vars = JSONObject()
        logins.forEachIndexed { i, l -> vars.put("l$i", l) }
        val data = post("query FavStreams($decl) {\n$body\n}", vars)
        val out = ArrayList<StreamItem>()
        for (i in logins.indices) {
            val user = data.optJSONObject("u$i") ?: continue
            val stream = user.optJSONObject("stream") ?: continue
            out.add(
                StreamItem(
                    login = user.optString("login").ifEmpty { logins[i] }.lowercase(),
                    displayName = user.optString("displayName").ifEmpty { logins[i] },
                    avatarUrl = user.optString("profileImageURL").ifEmpty { null },
                    title = stream.optString("title"),
                    game = stream.optJSONObject("game")?.optString("displayName")?.ifEmpty { null },
                    viewers = stream.optInt("viewersCount", 0),
                    previewUrl = stream.optString("previewImageURL").ifEmpty { null }
                )
            )
        }
        return out
    }

    private suspend fun post(query: String, variables: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        val body = JSONObject().put("query", query).put("variables", variables).toString()
        val req = Request.Builder().url(url).header("Client-Id", CLIENT_ID)
            .post(body.toRequestBody(json)).build()
        http.newCall(req).await().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw StreamsException("HTTP ${resp.code}")
            val root = JSONObject(text)
            root.optJSONArray("errors")?.optJSONObject(0)?.optString("message")?.takeIf { it.isNotEmpty() }
                ?.let { throw StreamsException("Twitch: $it") }
            root.optJSONObject("data") ?: throw StreamsException("Пустой ответ Twitch")
        }
    }

    /**
     * Без лимитов — одна страница в [pageSize] стримов, как раньше. С лимитами онлайна/фолловеров
     * просматриваем до [MAX_SCAN_REQUESTS] страниц по [SCAN_PAGE_SIZE] (у Twitch first ≤ 30) и отдаём [pageSize] подходящих;
     * курсор указывает на последний просмотренный стрим, поэтому «Ещё» продолжает с того же места.
     * Список идёт по убыванию зрителей, так что при minViewers просмотр можно закончить, дойдя до порога.
     */
    private suspend fun topStreams(cursor: String?, filter: StreamFilter): Page<StreamItem> {
        val limited = filter.hasLimits
        val perRequest = if (limited) SCAN_PAGE_SIZE else pageSize
        val maxRequests = if (limited) MAX_SCAN_REQUESTS else 1
        val query = if (filter.needsFollowers) STREAMS_QUERY_WITH_FOLLOWERS else STREAMS_QUERY

        // НЕ ПРОВЕРЕНО на живом Twitch: форма фильтров (язык — код заглавными, теги — freeformTags как массив строк).
        val opts = JSONObject().put("sort", "VIEWER_COUNT")
        if (filter.languages.isNotEmpty()) {
            opts.put("broadcasterLanguages", JSONArray(filter.languages.map { it.uppercase() }))
        }
        if (filter.tags.isNotEmpty()) {
            opts.put("freeformTags", JSONArray(filter.tags))
        }

        val items = ArrayList<StreamItem>()
        var after = cursor
        var next: String? = null
        var requests = 0
        var finished = false
        while (!finished && requests < maxRequests) {
            requests++
            val vars = JSONObject().put("first", perRequest).put("options", opts)
            if (after != null) vars.put("after", after)
            val streams = post(query, vars).optJSONObject("streams")
                ?: throw StreamsException("В ответе нет списка стримов")
            val edges = streams.optJSONArray("edges") ?: throw StreamsException("В ответе нет списка стримов")
            var last: String? = null
            var cut = false
            for (i in 0 until edges.length()) {
                val e = edges.optJSONObject(i) ?: continue
                last = e.optString("cursor").ifEmpty { last }
                val n = e.optJSONObject("node") ?: continue
                val b = n.optJSONObject("broadcaster") ?: continue
                val login = b.optString("login").lowercase()
                if (login.isEmpty()) continue
                val item = StreamItem(
                    login = login,
                    displayName = b.optString("displayName").ifEmpty { login },
                    avatarUrl = b.optString("profileImageURL").ifEmpty { null },
                    title = n.optString("title"),
                    game = n.optJSONObject("game")?.optString("displayName")?.ifEmpty { null },
                    viewers = n.optInt("viewersCount", 0),
                    previewUrl = n.optString("previewImageURL").ifEmpty { null },
                    followers = b.optJSONObject("followers")?.let {
                        if (it.has("totalCount") && !it.isNull("totalCount")) it.optInt("totalCount") else null
                    }
                )
                if (limited) {
                    // Дальше только меньше зрителей — подходящих больше не будет.
                    if (filter.minViewers != null && item.viewers < filter.minViewers) {
                        next = null; finished = true; cut = true; break
                    }
                    if (!filter.accepts(item)) continue
                }
                items.add(item)
                if (limited && items.size >= pageSize) {
                    next = last; finished = true; cut = true; break
                }
            }
            if (cut) break
            val hasNext = streams.optJSONObject("pageInfo")?.optBoolean("hasNextPage", false) == true
            if (hasNext && last != null) {
                after = last
                next = last // если упёрлись в лимит просмотра — «Ещё» продолжит отсюда
            } else {
                next = null; finished = true
            }
        }
        return Page(items, next)
    }

    /** Поиск по логину: один канал; офлайн-канал возвращается с viewers = 0 и пустым title. */
    private suspend fun searchByLogin(login: String): Page<StreamItem> {
        val user = post(USER_QUERY, JSONObject().put("login", login)).optJSONObject("user")
            ?: return Page(emptyList(), null)
        val stream = user.optJSONObject("stream")
        val item = StreamItem(
            login = user.optString("login").ifEmpty { login }.lowercase(),
            displayName = user.optString("displayName").ifEmpty { login },
            avatarUrl = user.optString("profileImageURL").ifEmpty { null },
            title = stream?.optString("title").orEmpty(),
            game = stream?.optJSONObject("game")?.optString("displayName")?.ifEmpty { null },
            viewers = stream?.optInt("viewersCount", 0) ?: 0,
            previewUrl = stream?.optString("previewImageURL")?.ifEmpty { null }
        )
        return Page(listOf(item), null)
    }

    companion object {
        const val STREAMS_QUERY = """query Streams(${'$'}first: Int!, ${'$'}after: Cursor, ${'$'}options: StreamOptions) {
  streams(first: ${'$'}first, after: ${'$'}after, options: ${'$'}options) {
    edges { cursor node {
      title viewersCount previewImageURL(width: 320, height: 180)
      game { displayName }
      broadcaster { login displayName profileImageURL(width: 150) }
    } }
    pageInfo { hasNextPage }
  }
}"""
        /** Тот же запрос, но с числом фолловеров стримера (поле User.followers уже используется в GetChannelMeta). */
        val STREAMS_QUERY_WITH_FOLLOWERS: String = STREAMS_QUERY.replace(
            "broadcaster { login displayName profileImageURL(width: 150) }",
            "broadcaster { login displayName profileImageURL(width: 150) followers { totalCount } }"
        )
        /** Twitch принимает first от 1 до 30. */
        private const val SCAN_PAGE_SIZE = 30
        private const val LIVE_CHUNK = 10
        private const val MAX_SCAN_REQUESTS = 15
        private const val USER_FIELDS = """login displayName profileImageURL(width: 150)
    stream { title viewersCount previewImageURL(width: 320, height: 180) game { displayName } }"""
        const val USER_QUERY = """query UserStream(${'$'}login: String!) {
  user(login: ${'$'}login) {
    $USER_FIELDS
  }
}"""
    }
}
