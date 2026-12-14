package com.nullnumber1.aifit.core.speech

import android.os.StatFs
import java.io.File

/**
 * Usable bytes on the filesystem that holds [dir]. Injected into the download manager so tests do
 * not depend on the space of the machine running them.
 */
internal interface FreeSpace {
  fun usableBytes(dir: File): Long
}

/** Production [FreeSpace]: bytes available to the app on the filesystem of [dir]. */
internal object DefaultFreeSpace : FreeSpace {
  override fun usableBytes(dir: File): Long = StatFs(dir.path).availableBytes
}
