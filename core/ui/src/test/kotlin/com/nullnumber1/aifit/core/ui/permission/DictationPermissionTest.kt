package com.nullnumber1.aifit.core.ui.permission

import org.junit.Assert.assertEquals
import org.junit.Test

/** The classification must not be repeated in any screen (F11). */
class DictationPermissionTest {
  @Test
  fun `a grant is available for dictation whatever the rationale`() {
    assertEquals(DictationPermission.Granted, dictationPermission(true, false))
    assertEquals(DictationPermission.Granted, dictationPermission(true, true))
  }

  @Test
  fun `a denial that still shows the dialog keeps the short message`() {
    assertEquals(DictationPermission.DeniedAskAgain, dictationPermission(false, true))
  }

  @Test
  fun `a denial that will not ask again is permanent`() {
    assertEquals(DictationPermission.DeniedPermanently, dictationPermission(false, false))
  }

  @Test
  fun `each result reaches exactly one screen action`() {
    val calls = mutableListOf<String>()
    dispatchDictationPermission(
      DictationPermission.Granted,
      onGranted = { calls += "granted" },
      onDenied = { calls += "denied" },
      onDeniedPermanently = { calls += "permanent" },
    )
    dispatchDictationPermission(
      DictationPermission.DeniedAskAgain,
      onGranted = { calls += "granted" },
      onDenied = { calls += "denied" },
      onDeniedPermanently = { calls += "permanent" },
    )
    dispatchDictationPermission(
      DictationPermission.DeniedPermanently,
      onGranted = { calls += "granted" },
      onDenied = { calls += "denied" },
      onDeniedPermanently = { calls += "permanent" },
    )

    assertEquals(listOf("granted", "denied", "permanent"), calls)
  }
}
