package com.nusadigital.museholder.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Satu sesi obrolan multi-agent di Ruang Kerja. */
@Entity(tableName = "relay_sessions")
data class RelaySession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val topic: String,
    /** ID akun peserta, dipisah koma, sesuai urutan giliran. */
    val accountIdsCsv: String,
    val createdAt: Long = System.currentTimeMillis()
)

/** Satu pesan dalam sesi relay (dari pengguna, dari sebuah akun Muse, atau sistem). */
@Entity(
    tableName = "relay_messages",
    foreignKeys = [
        ForeignKey(
            entity = RelaySession::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class RelayMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    /** ID akun Muse pengirim; null untuk pesan pengguna/sistem. */
    val accountId: Long? = null,
    /** Nama pengirim yang ditampilkan (nama akun / "Anda" / "Sistem"). */
    val senderLabel: String,
    val content: String,
    /** "USER", "AGENT", atau "SYSTEM". */
    val kind: String = "AGENT",
    val timestamp: Long = System.currentTimeMillis()
)
