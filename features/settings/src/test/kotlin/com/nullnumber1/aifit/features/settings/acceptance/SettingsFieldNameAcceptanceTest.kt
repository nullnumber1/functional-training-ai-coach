package com.nullnumber1.aifit.features.settings.acceptance

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.R
import com.nullnumber1.aifit.features.settings.vm.FakeCarried
import com.nullnumber1.aifit.features.settings.vm.FakePlaces
import com.nullnumber1.aifit.features.settings.vm.FakePool
import com.nullnumber1.aifit.features.settings.vm.SettingsEvent
import com.nullnumber1.aifit.features.settings.vm.SettingsPreviewAi
import com.nullnumber1.aifit.features.settings.vm.SettingsPreviewDeps
import com.nullnumber1.aifit.features.settings.vm.SettingsPreviewDictation
import com.nullnumber1.aifit.features.settings.vm.SettingsPreviewDocumentIo
import com.nullnumber1.aifit.features.settings.vm.SettingsRoute
import com.nullnumber1.aifit.features.settings.vm.SettingsSheet
import com.nullnumber1.aifit.features.settings.vm.SettingsViewModel
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Acceptance tests of #731 on the connected sheets "Base URL" and "Model". */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SettingsFieldNameAcceptanceTest {
  private val dispatcher = StandardTestDispatcher()

  @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = dispatcher))

  private lateinit var reader: FieldReader
  private lateinit var viewModel: SettingsViewModel

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `the field of the base URL has its name, empty and filled`() =
    assertNamed(SettingsSheet.BaseUrl, "Base URL")

  @Test
  fun `the field of the model has its name, empty and filled`() =
    assertNamed(SettingsSheet.Model, "Model")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `the Russian field of the base URL has its name, empty and filled`() =
    assertNamed(SettingsSheet.BaseUrl, "Базовый адрес")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `the Russian field of the model has its name, empty and filled`() =
    assertNamed(SettingsSheet.Model, "Модель")

  @Test
  fun `the field with an error gives its name and the error`() {
    start()
    open(SettingsSheet.BaseUrl)
    replace("http://example.test/v1/")

    val error = string(R.string.settings_sheet_base_url_error_https)
    assertTrue(error in reader.texts(), "no error \"$error\" in ${reader.texts()}")
    assertName("Base URL", "with an error")
  }

  @Test
  fun `the name follows the sheet that is opened next`() {
    start()
    open(SettingsSheet.BaseUrl)
    assertName("Base URL", "the first sheet")

    send(SettingsEvent.Dismiss)
    compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
    open(SettingsSheet.Model)

    assertName("Model", "the next sheet")
    assertEquals(0, reader.texts().count { it == "Base URL" }, "${reader.texts()}")
  }

  @Test
  fun `the cursor moves through the text of both fields`() {
    start()
    open(SettingsSheet.BaseUrl)
    replace("https://example.test/v1/")
    reader.assertCursorMovesThroughText()

    send(SettingsEvent.Dismiss)
    open(SettingsSheet.Model)
    replace("synthetic-model")
    reader.assertCursorMovesThroughText()
  }

  private fun assertNamed(sheet: SettingsSheet, name: String) {
    start()
    open(sheet)

    replace("https://example.test/v1/")
    assertName(name, "filled")
    replace("")
    assertName(name, "empty")
  }

  private fun assertName(name: String, state: String) {
    val texts = reader.texts()
    assertEquals(1, texts.count { it == name }, "$state: names \"$name\" of the field in $texts")
  }

  private fun start() {
    reader = FieldReader(compose, hasSetTextAction())
    val deps = SettingsPreviewDeps(Profile("synthetic goals", 2))
    val ai = SettingsPreviewAi()
    viewModel =
      SettingsViewModel(
        settings = deps,
        profile = deps.profile,
        equipment = deps,
        backup = deps.backup,
        checker = ai,
        clients = ai,
        documents = SettingsPreviewDocumentIo(),
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        dictation = SettingsPreviewDictation(),
        appScope = CoroutineScope(dispatcher),
        places = FakePlaces(emptyList()),
        pool = FakePool(),
        carried = FakeCarried(),
      )
    compose.setContent { AppTheme { Surface { SettingsRoute(viewModel) } } }
    settle()
  }

  private fun open(sheet: SettingsSheet) = send(SettingsEvent.Open(sheet))

  private fun send(event: SettingsEvent) {
    compose.runOnIdle { viewModel.onEvent(event) }
    settle()
  }

  private fun replace(text: String) {
    compose.onNode(hasSetTextAction()).performTextReplacement(text)
    settle()
  }

  private fun settle() {
    compose.waitForIdle()
    dispatcher.scheduler.advanceUntilIdle()
    compose.waitForIdle()
  }

  private fun string(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)
}
