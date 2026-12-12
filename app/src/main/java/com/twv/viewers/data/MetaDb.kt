package com.twv.viewers.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import com.twv.viewers.CachedMeta
import com.twv.viewers.LoggedMessage
import com.twv.viewers.MessageLog
import com.twv.viewers.Meta
import com.twv.viewers.MetaCache

@Entity(tableName = "meta")
data class MetaEntity(
    @PrimaryKey val login: String,
    val displayName: String,
    val avatarUrl: String?,
    val createdAt: String?,
    val followers: Int?,
    val updatedAt: Long
)

@Dao
interface MetaDao {
    @Query("SELECT * FROM meta WHERE login = :login LIMIT 1")
    suspend fun get(login: String): MetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(e: MetaEntity)

    /** Чистка старых записей, чтобы кэш не рос бесконечно. */
    @Query("DELETE FROM meta WHERE updatedAt < :olderThan")
    suspend fun deleteOlderThan(olderThan: Long)
}

@Entity(tableName = "chat_log", indices = [Index("login")])
data class ChatLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val login: String,
    val channel: String,
    val text: String,
    val ts: Long
)

@Dao
interface ChatLogDao {
    @Insert
    suspend fun add(e: ChatLogEntity)

    @Query("SELECT * FROM chat_log WHERE login = :login ORDER BY ts DESC LIMIT 1000")
    suspend fun history(login: String): List<ChatLogEntity>

    @Query("DELETE FROM chat_log WHERE channel = :channel")
    suspend fun deleteChannel(channel: String)

    @Query("DELETE FROM chat_log")
    suspend fun deleteAll()
}

@Database(entities = [MetaEntity::class, ChatLogEntity::class], version = 2, exportSchema = false)
abstract class MetaDb : RoomDatabase() {
    abstract fun dao(): MetaDao
    abstract fun chatDao(): ChatLogDao
}

/** Журнал сообщений зрителей на диске; ошибки диска не ломают сбор. */
class RoomMessageLog(private val dao: ChatLogDao) : MessageLog {
    override suspend fun add(login: String, channel: String, text: String, ts: Long) {
        try { dao.add(ChatLogEntity(login = login, channel = channel, text = text, ts = ts)) }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) {}
    }

    override suspend fun history(login: String): List<LoggedMessage> = try {
        dao.history(login).map { LoggedMessage(it.channel, it.text, it.ts) }
    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
    catch (_: Exception) { emptyList() }

    override suspend fun clearChannel(channel: String) {
        try { dao.deleteChannel(channel.lowercase()) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) {}
    }

    override suspend fun clearAll() {
        try { dao.deleteAll() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) {}
    }
}

/** Реализация [MetaCache] поверх Room. Ошибки диска не должны ломать сбор зрителей. */
class RoomMetaCache(private val dao: MetaDao) : MetaCache {
    override suspend fun get(login: String): CachedMeta? = try {
        dao.get(login)?.let {
            CachedMeta(Meta(it.displayName, it.avatarUrl, it.createdAt, it.followers), it.updatedAt)
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    override suspend fun put(login: String, meta: Meta, updatedAt: Long) {
        try {
            dao.put(MetaEntity(login, meta.displayName, meta.avatarUrl, meta.createdAt, meta.followers, updatedAt))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    suspend fun cleanup(now: Long, maxAgeMs: Long = 30L * 24 * 3600 * 1000) {
        try { dao.deleteOlderThan(now - maxAgeMs) } catch (_: Exception) {}
    }
}
