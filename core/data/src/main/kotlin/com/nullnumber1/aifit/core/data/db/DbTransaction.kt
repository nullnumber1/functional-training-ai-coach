package com.nullnumber1.aifit.core.data.db

import androidx.room.withTransaction

/**
 * One unit of work in a single database transaction. Repositories called inside [run] that open
 * their own transaction join this one, so all of their writes commit or roll back together.
 */
interface DbTransaction {
  suspend fun <T> run(block: suspend () -> T): T
}

/** Room-backed [DbTransaction]; the writes of the block share one Room transaction. */
class RoomDbTransaction(private val db: AifitDatabase) : DbTransaction {
  override suspend fun <T> run(block: suspend () -> T): T = db.withTransaction { block() }
}
