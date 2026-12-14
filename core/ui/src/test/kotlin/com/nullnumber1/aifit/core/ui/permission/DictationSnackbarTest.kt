package com.nullnumber1.aifit.core.ui.permission

import androidx.compose.material3.SnackbarDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The permanent case is the only one that offers settings and stays on screen. */
class DictationSnackbarTest {
  private var actions = emptyList<String>()

  @Test
  fun `permanent denial offers settings and stays until dismissed`() {
    val snack =
      snack(isPermanent = true, isDownloadFailed = false, canRetry = true, retryText = "Retry")

    assertEquals("Settings", snack.actionLabel)
    assertEquals(SnackbarDuration.Indefinite, snack.duration)
    snack.onAction()
    assertEquals(listOf("settings"), actions)
  }

  @Test
  fun `first denial keeps the short message without an action`() {
    val snack = snack(isPermanent = false, isDownloadFailed = false)

    assertNull(snack.actionLabel)
    assertEquals(SnackbarDuration.Short, snack.duration)
    snack.onAction()
    assertEquals(emptyList<String>(), actions)
  }

  @Test
  fun `a failed download keeps its retry action and timing`() {
    val snack = snack(isPermanent = false, isDownloadFailed = true)

    assertEquals("Retry", snack.actionLabel)
    assertEquals(SnackbarDuration.Long, snack.duration)
    snack.onAction()
    assertEquals(listOf("retry"), actions)
  }

  @Test
  fun `a download that cannot be retried has no action`() {
    val snack = snack(isPermanent = false, isDownloadFailed = true, canRetry = false)

    assertNull(snack.actionLabel)
    assertEquals(SnackbarDuration.Short, snack.duration)
  }

  private fun snack(
    isPermanent: Boolean,
    isDownloadFailed: Boolean,
    canRetry: Boolean = true,
    retryText: String? = "Retry",
  ) =
    dictationSnackbar(
      message = "No microphone access",
      isPermanent = isPermanent,
      isDownloadFailed = isDownloadFailed,
      openSettingsText = "Settings",
      retryText = retryText,
      canRetry = canRetry,
      onRetry = { actions += "retry" },
      onOpenSettings = { actions += "settings" },
    )
}
