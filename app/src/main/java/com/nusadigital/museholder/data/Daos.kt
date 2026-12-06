package com.nusadigital.museholder.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY id ASC")
    fun observeAll(): Flow<List<Account>>

    @Query("SELECT * FROM accounts ORDER BY id ASC")
    suspend fun getAll(): List<Account>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getById(id: Long): Account?

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun count(): Int

    @Insert
    suspend fun insert(account: Account): Long

    @Update
    suspend fun update(account: Account)

    @Delete
    suspend fun delete(account: Account)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface RelayDao {
    @Insert
    suspend fun insertSession(session: RelaySession): Long

    /** Cari sesi berdasarkan topik (dipakai chat langsung: "langsung:<accountId>"). */
    @Query("SELECT * FROM relay_sessions WHERE topic = :topic ORDER BY createdAt DESC LIMIT 1")
    suspend fun getSessionByTopic(topic: String): RelaySession?

    @Query("SELECT * FROM relay_sessions ORDER BY createdAt DESC")
    fun observeSessions(): Flow<List<RelaySession>>

    @Query("SELECT * FROM relay_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC, id ASC")
    fun observeMessages(sessionId: Long): Flow<List<RelayMessage>>

    @Query("SELECT * FROM relay_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC, id ASC")
    suspend fun getMessages(sessionId: Long): List<RelayMessage>

    @Insert
    suspend fun insertMessage(message: RelayMessage): Long

    @Query("DELETE FROM relay_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)
}
