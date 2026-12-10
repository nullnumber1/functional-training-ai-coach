package com.nullnumber1.aifit.core.data.profile

import com.nullnumber1.aifit.core.data.db.ProfileDao
import com.nullnumber1.aifit.core.data.db.ProfileEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** [ProfileRepository] backed by the single row of Room v1. */
class RoomProfileRepository(private val dao: ProfileDao) : ProfileRepository {
  override fun observe(): Flow<Profile?> = dao.observe().map { entity -> entity?.toProfile() }

  override suspend fun get(): Profile? = dao.get()?.toProfile()

  override suspend fun save(profile: Profile): Unit = dao.upsert(profile.toEntity())
}

private fun ProfileEntity.toProfile(): Profile = Profile(seed, frequencyPerWeek)

private fun Profile.toEntity(): ProfileEntity =
  ProfileEntity(id = ProfileEntity.ID, seed = seed, frequencyPerWeek = frequencyPerWeek)
