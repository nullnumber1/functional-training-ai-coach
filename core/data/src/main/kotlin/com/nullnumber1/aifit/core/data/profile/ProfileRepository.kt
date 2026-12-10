package com.nullnumber1.aifit.core.data.profile

import kotlinx.coroutines.flow.Flow

/** Storage of the single [Profile]; it does not exist until the first save. */
interface ProfileRepository {
  /** `null` until the profile has been saved. */
  fun observe(): Flow<Profile?>

  suspend fun get(): Profile?

  /** Overwrites the single profile. */
  suspend fun save(profile: Profile)
}
