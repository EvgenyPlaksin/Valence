package com.lnight.valence.server.store

import com.zaxxer.hikari.HikariDataSource
import kotlinx.coroutines.CoroutineDispatcher
import java.sql.Timestamp
import java.time.Instant

class PostgresBlobRecordStore(
    private val dataSource: HikariDataSource,
    private val dispatcher: CoroutineDispatcher,
) : BlobRecordStore {
    override suspend fun insertIfAbsent(record: BlobRecord): Boolean =
        dataSource.withConnection(dispatcher) { connection ->
            connection
                .prepareStatement(
                    """
                    INSERT INTO blob_record (blob_id, size_bytes, created_at, expires_at)
                    VALUES (?, ?, ?, ?)
                    ON CONFLICT (blob_id) DO NOTHING
                    """.trimIndent(),
                ).use { statement ->
                    statement.setString(BLOB_ID_PARAMETER, record.blobId)
                    statement.setLong(SIZE_PARAMETER, record.sizeBytes)
                    statement.setTimestamp(
                        CREATED_AT_PARAMETER,
                        Timestamp.from(Instant.ofEpochMilli(record.createdAtMillis)),
                    )
                    statement.setTimestamp(
                        EXPIRES_AT_PARAMETER,
                        Timestamp.from(Instant.ofEpochMilli(record.expiresAtMillis)),
                    )
                    statement.executeUpdate() == 1
                }
        }

    override suspend fun findUnexpired(
        blobId: String,
        nowMillis: Long,
    ): BlobRecord? =
        dataSource.withConnection(dispatcher) { connection ->
            connection
                .prepareStatement(
                    """
                    SELECT blob_id, size_bytes, created_at, expires_at
                    FROM blob_record
                    WHERE blob_id = ? AND expires_at > ?
                    """.trimIndent(),
                ).use { statement ->
                    statement.setString(1, blobId)
                    statement.setTimestamp(2, Timestamp.from(Instant.ofEpochMilli(nowMillis)))
                    statement.executeQuery().use { result ->
                        if (!result.next()) {
                            null
                        } else {
                            BlobRecord(
                                blobId = result.getString("blob_id"),
                                sizeBytes = result.getLong("size_bytes"),
                                createdAtMillis = result.getTimestamp("created_at").toInstant().toEpochMilli(),
                                expiresAtMillis = result.getTimestamp("expires_at").toInstant().toEpochMilli(),
                            )
                        }
                    }
                }
        }

    override suspend fun delete(blobId: String) {
        dataSource.withConnection(dispatcher) { connection ->
            connection.prepareStatement("DELETE FROM blob_record WHERE blob_id = ?").use { statement ->
                statement.setString(1, blobId)
                statement.executeUpdate()
            }
        }
    }

    override suspend fun purgeExpired(nowMillis: Long): List<String> =
        dataSource.inTransaction(dispatcher) { connection ->
            val acquired =
                connection.prepareStatement("SELECT pg_try_advisory_xact_lock(?)").use { statement ->
                    statement.setLong(1, BLOB_PURGE_LOCK_ID)
                    statement.executeQuery().use { result ->
                        result.next()
                        result.getBoolean(1)
                    }
                }
            if (!acquired) return@inTransaction emptyList()
            connection
                .prepareStatement("DELETE FROM blob_record WHERE expires_at <= ? RETURNING blob_id")
                .use { statement ->
                    statement.setTimestamp(1, Timestamp.from(Instant.ofEpochMilli(nowMillis)))
                    statement.executeQuery().use { result ->
                        buildList {
                            while (result.next()) add(result.getString("blob_id"))
                        }
                    }
                }
        }

    companion object {
        const val BLOB_PURGE_LOCK_ID = 0x56414C454E4346L
        private const val BLOB_ID_PARAMETER = 1
        private const val SIZE_PARAMETER = 2
        private const val CREATED_AT_PARAMETER = 3
        private const val EXPIRES_AT_PARAMETER = 4
    }
}
