package com.nullnumber1.aifit.features.onboarding.vm

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.nullnumber1.aifit.core.ai.client.AiConfig
import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.usecase.ConnectionResult
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_ID
import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_NAME
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.DictationFailure
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.SpeechModelFailure
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.component.SpeechDownloadFailure
import com.nullnumber1.aifit.core.ui.component.SpeechDownloadStatus
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.features.onboarding.ConnectionCheckUi
import com.nullnumber1.aifit.features.onboarding.ConnectionFailure
import com.nullnumber1.aifit.features.onboarding.OnboardingBaseUrlError
import com.nullnumber1.aifit.features.onboarding.OnboardingEvent
import com.nullnumber1.aifit.features.onboarding.OnboardingUiState
import java.io.IOException
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private const val DEFAULT_SEED = "Synthetic seed from the onboarding module"
private const val BASE_URL = "https://synthetic.invalid/v1"
private const val MODEL = "model-a"

class OnboardingViewModelTest {

  private val dispatcher = StandardTestDispatcher()

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `initial state comes from storage or defaults`() =
    runTest(dispatcher) {
      val inventory =
        mapOf<EquipmentRef, EquipmentStatus>(
          EquipmentRef.BuiltIn(Equipment.Barbell) to EquipmentStatus.Available,
        )
      val stored =
        viewModel(
          PreviewDeps(Profile("stored seed", 3)),
          places =
            PreviewPlaces(
              initial =
                listOf(Place(DEFAULT_PLACE_ID, DEFAULT_PLACE_NAME, PlaceType.Gym, inventory)),
            ),
        )
      val fresh = viewModel()
      advanceUntilIdle()

      assertEquals(
        OnboardingUiState(
          seed = "stored seed",
          frequency = 3,
          places =
            listOf(
              PlaceDraft(
                id = DEFAULT_PLACE_ID,
                name = DEFAULT_PLACE_NAME,
                type = PlaceType.Gym,
                weatherMatters = false,
                inventory =
                  mapOf(EquipmentRef.BuiltIn(Equipment.Barbell) to EquipmentStatus.Available),
                inventoryEdited = true,
                weatherTouched = true,
              ),
            ),
          baseUrl = BASE_URL,
          model = MODEL,
        ),
        stored.state.value.form,
      )
      val form = fresh.state.value.form
      assertEquals(DEFAULT_SEED, form.seed)
      assertNull(form.frequency)
      assertEquals("", form.apiKey)
      assertTrue(form.places.isEmpty())
    }

  @Test
  fun `check reports checking then ok and maps ai and transport failures`() =
    runTest(dispatcher) {
      val ai = PreviewAi().apply { gate = CompletableDeferred() }
      val viewModel = viewModel(ai = ai)
      advanceUntilIdle()
      viewModel.onEvent(OnboardingEvent.ApiKey("  synthetic-key  "))

      viewModel.checkConnection()
      advanceUntilIdle()
      assertEquals(ConnectionCheckUi.Checking, viewModel.state.value.form.connection)
      assertEquals(1, ai.clients.size)
      ai.gate!!.complete(Unit)
      advanceUntilIdle()
      assertEquals(ConnectionCheckUi.Ok, viewModel.state.value.form.connection)
      assertEquals(AiConfig(BASE_URL, MODEL, "synthetic-key"), ai.configs.single())

      val cases =
        listOf(
          AiError.Network("synthetic network error") to ConnectionFailure.Offline,
          AiError.Timeout to ConnectionFailure.Timeout,
          AiError.Http(401, "") to ConnectionFailure.Unauthorized,
          AiError.Http(403, "") to ConnectionFailure.Unauthorized,
          AiError.RateLimited(null) to ConnectionFailure.RateLimited,
          AiError.Http(400, "") to ConnectionFailure.Rejected,
          AiError.Http(500, "") to ConnectionFailure.Server,
          AiError.InvalidResponse("synthetic bad json") to ConnectionFailure.InvalidAnswer,
          AiError.Refused to ConnectionFailure.InvalidAnswer,
          AiError.Truncated to ConnectionFailure.InvalidAnswer,
        )
      cases.forEach { (error, expected) ->
        val failed = viewModel(ai = PreviewAi(ConnectionResult.Failed(error)))
        advanceUntilIdle()
        failed.onEvent(OnboardingEvent.ApiKey("synthetic-key"))
        failed.checkConnection()
        advanceUntilIdle()
        assertEquals(ConnectionCheckUi.Failed(expected), failed.state.value.form.connection)
      }
    }

  @Test
  fun `check without ready ai fields does not call the checker`() =
    runTest(dispatcher) {
      val ai = PreviewAi()
      val viewModel = viewModel(PreviewDeps(ai = previewAi(baseUrl = "")), ai = ai)
      advanceUntilIdle()

      viewModel.checkConnection()
      advanceUntilIdle()
      assertTrue(ai.clients.isEmpty())
      assertTrue(ai.configs.isEmpty())
      assertEquals(ConnectionCheckUi.Idle, viewModel.state.value.form.connection)
    }

  @Test
  fun `finish persists profile places ai settings and reports done`() =
    runTest(dispatcher) {
      val deps = PreviewDeps(ai = previewAi("  $BASE_URL  ", "  $MODEL  "))
      val viewModel = viewModel(deps)
      advanceUntilIdle()
      fill(viewModel)
      viewModel.onEvent(OnboardingEvent.ApiKey("  synthetic-key  "))

      viewModel.finish()
      advanceUntilIdle()

      assertEquals(Profile("stored seed", 2), deps.saves.single())
      assertEquals("Gym", viewModel.state.value.form.places.last().name)
      assertEquals(BASE_URL to MODEL, deps.endpoint)
      assertEquals("synthetic-key", deps.key)
      assertTrue(deps.completed)
      assertFalse(viewModel.state.value.form.saving)
      assertFalse(viewModel.state.value.saveError)
      viewModel.events.test {
        assertEquals(OnboardingNavigation.Done, awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `finish saves a custom frequency`() =
    runTest(dispatcher) {
      val deps = PreviewDeps()
      val viewModel = viewModel(deps)
      advanceUntilIdle()
      fill(viewModel, frequency = 5)

      viewModel.finish()
      advanceUntilIdle()

      assertEquals(Profile("stored seed", 5), deps.saves.single())
      assertTrue(deps.completed)
    }

  @Test
  fun `finish rejects a frequency above seven`() =
    runTest(dispatcher) {
      val deps = PreviewDeps()
      val viewModel = viewModel(deps)
      advanceUntilIdle()
      fill(viewModel, frequency = 8)

      viewModel.finish()
      advanceUntilIdle()

      assertTrue(deps.saves.isEmpty())
      assertFalse(deps.completed)
    }

  @Test
  fun `optional ai fields are written only when filled`() =
    runTest(dispatcher) {
      val withoutKeyDeps = PreviewDeps()
      val withoutKey = viewModel(withoutKeyDeps)
      advanceUntilIdle()
      fill(withoutKey)
      withoutKey.finish()
      advanceUntilIdle()
      assertNull(withoutKeyDeps.key)
      assertEquals(BASE_URL to MODEL, withoutKeyDeps.endpoint)
      assertTrue(withoutKeyDeps.completed)

      val withoutEndpointDeps = PreviewDeps(ai = previewAi("  ", "  "))
      val withoutEndpoint = viewModel(withoutEndpointDeps)
      advanceUntilIdle()
      fill(withoutEndpoint)
      withoutEndpoint.onEvent(OnboardingEvent.ApiKey("synthetic-key"))
      withoutEndpoint.finish()
      advanceUntilIdle()
      assertNull(withoutEndpointDeps.endpoint)
      assertEquals("synthetic-key", withoutEndpointDeps.key)
      assertTrue(withoutEndpointDeps.completed)
    }

  @Test
  fun `finish with a base url and no model completes without an endpoint`() =
    runTest(dispatcher) {
      // The model is missing, so the endpoint is incomplete: its invalid URL is not validated.
      val deps = PreviewDeps(ai = previewAi("http://synthetic.invalid/v1", ""))
      val viewModel = viewModel(deps)
      advanceUntilIdle()
      fill(viewModel)

      viewModel.finish()
      advanceUntilIdle()

      assertTrue(deps.completed)
      assertNull(deps.endpoint)
      assertNull(viewModel.state.value.form.baseUrlError)
      assertFalse(viewModel.state.value.saveError)
      assertFalse(viewModel.state.value.form.saving)
      viewModel.events.test {
        assertEquals(OnboardingNavigation.Done, awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `finish rejects an invalid base url before saving anything`() =
    runTest(dispatcher) {
      val deps = PreviewDeps(ai = previewAi("http://synthetic.invalid/v1", MODEL))
      val viewModel = viewModel(deps)
      advanceUntilIdle()
      fill(viewModel)

      viewModel.finish()
      advanceUntilIdle()

      assertEquals(OnboardingBaseUrlError.NotHttps, viewModel.state.value.form.baseUrlError)
      assertFalse(viewModel.state.value.saveError)
      assertFalse(viewModel.state.value.form.saving)
      assertTrue(deps.saves.isEmpty())
      assertNull(deps.endpoint)
      assertNull(deps.key)
      assertFalse(deps.completed)
      viewModel.events.test { expectNoEvents() }

      viewModel.onEvent(OnboardingEvent.BaseUrl("HTTPS://synthetic.invalid/v1"))
      assertNull(viewModel.state.value.form.baseUrlError)
      viewModel.finish()
      advanceUntilIdle()

      assertEquals(BASE_URL to MODEL, deps.endpoint)
      assertTrue(deps.completed)
      assertFalse(viewModel.state.value.saveError)
    }

  @Test
  fun `finish normalizes an uppercase https scheme before saving`() =
    runTest(dispatcher) {
      val deps = PreviewDeps(ai = previewAi("HTTPS://synthetic.invalid/v1", MODEL))
      val viewModel = viewModel(deps)
      advanceUntilIdle()
      fill(viewModel)

      viewModel.finish()
      advanceUntilIdle()

      assertEquals(BASE_URL to MODEL, deps.endpoint)
      assertFalse(viewModel.state.value.saveError)
      assertTrue(deps.completed)
    }

  @Test
  fun `failed save clears saving exposes an error and skips done`() =
    runTest(dispatcher) {
      val deps = PreviewDeps().apply { failSave = true }
      val viewModel = viewModel(deps)
      advanceUntilIdle()
      fill(viewModel)

      viewModel.finish()
      advanceUntilIdle()

      assertTrue(viewModel.state.value.saveError)
      assertFalse(viewModel.state.value.form.saving)
      assertFalse(deps.completed)
      viewModel.events.test { expectNoEvents() }
      viewModel.onSaveErrorShown()
      assertFalse(viewModel.state.value.saveError)
    }

  @Test
  fun `input before load completes is ignored`() =
    runTest(dispatcher) {
      val deps = PreviewDeps().apply { loadGate = CompletableDeferred() }
      val viewModel = viewModel(deps)
      advanceUntilIdle()

      assertTrue(viewModel.state.value.loading)
      viewModel.onEvent(OnboardingEvent.Seed("too early"))
      assertEquals("", viewModel.state.value.form.seed)

      deps.loadGate!!.complete(Unit)
      advanceUntilIdle()
      assertFalse(viewModel.state.value.loading)
      assertEquals(DEFAULT_SEED, viewModel.state.value.form.seed)
    }

  @Test
  fun `load failure exposes an error and retry reloads`() =
    runTest(dispatcher) {
      val deps = PreviewDeps().apply { failLoad = true }
      val viewModel = viewModel(deps)
      advanceUntilIdle()

      assertTrue(viewModel.state.value.loadError)
      assertFalse(viewModel.state.value.loading)
      deps.failLoad = false
      viewModel.retryLoad()
      advanceUntilIdle()

      assertFalse(viewModel.state.value.loadError)
      assertEquals(DEFAULT_SEED, viewModel.state.value.form.seed)
    }

  @Test
  fun `changing a key during a check cancels the stale result`() =
    runTest(dispatcher) {
      val ai = PreviewAi().apply { gate = CompletableDeferred() }
      val viewModel = viewModel(ai = ai)
      advanceUntilIdle()
      viewModel.onEvent(OnboardingEvent.ApiKey("old-key"))

      viewModel.checkConnection()
      advanceUntilIdle()
      assertEquals(ConnectionCheckUi.Checking, viewModel.state.value.form.connection)

      viewModel.onEvent(OnboardingEvent.ApiKey("new-key"))
      assertEquals(ConnectionCheckUi.Idle, viewModel.state.value.form.connection)
      ai.gate!!.complete(Unit)
      advanceUntilIdle()
      assertEquals(ConnectionCheckUi.Idle, viewModel.state.value.form.connection)

      viewModel.checkConnection()
      advanceUntilIdle()
      assertEquals(2, ai.clients.size)
      assertEquals(ConnectionCheckUi.Ok, viewModel.state.value.form.connection)
      assertEquals(AiConfig(BASE_URL, MODEL, "new-key"), ai.configs.last())
    }

  @Test
  fun `throwing checker is reported as offline`() =
    runTest(dispatcher) {
      val ai = PreviewAi().apply { failure = IOException("synthetic transport failure") }
      val viewModel = viewModel(ai = ai)
      advanceUntilIdle()
      viewModel.onEvent(OnboardingEvent.ApiKey("synthetic-key"))

      viewModel.checkConnection()
      advanceUntilIdle()
      assertEquals(
        ConnectionCheckUi.Failed(ConnectionFailure.Offline),
        viewModel.state.value.form.connection,
      )
    }

  @Test
  fun `repeated check and finish are single shot`() =
    runTest(dispatcher) {
      val deps = PreviewDeps()
      val ai = PreviewAi()
      val viewModel = viewModel(deps, ai = ai)
      advanceUntilIdle()
      viewModel.onEvent(OnboardingEvent.ApiKey("synthetic-key"))

      viewModel.checkConnection()
      viewModel.checkConnection()
      advanceUntilIdle()
      assertEquals(1, ai.clients.size)

      fill(viewModel)
      viewModel.finish()
      viewModel.finish()
      advanceUntilIdle()
      assertEquals(1, deps.saves.size)
    }

  @Test
  fun `dictation starts stops and appends recognized text to the seed`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val viewModel = viewModel(dictation = dictation)
      advanceUntilIdle()
      viewModel.onEvent(OnboardingEvent.Seed("was"))

      assertEquals(DictationButtonState.Idle, viewModel.state.value.dictationButton)
      viewModel.onDictate()
      advanceUntilIdle()
      assertEquals(listOf("start"), dictation.commands)
      assertEquals(DictationButtonState.Recording, viewModel.state.value.dictationButton)

      viewModel.onDictate()
      advanceUntilIdle()
      assertEquals(listOf("start", "stop"), dictation.commands)
      assertEquals(DictationButtonState.Busy, viewModel.state.value.dictationButton)

      dictation.publish(DictationState.Recognized("text"))
      advanceUntilIdle()
      assertEquals("was text", viewModel.state.value.form.seed)
      assertEquals(listOf("start", "stop", "reset"), dictation.commands)
      assertEquals(DictationButtonState.Idle, viewModel.state.value.dictationButton)
    }

  @Test
  fun `recognized text fills an empty seed and keeps a typed one`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val viewModel = viewModel(dictation = dictation)
      advanceUntilIdle()
      viewModel.onEvent(OnboardingEvent.Seed(""))
      viewModel.onDictate()
      advanceUntilIdle()

      dictation.publish(DictationState.Recognized("hello"))
      advanceUntilIdle()
      assertEquals("hello", viewModel.state.value.form.seed)

      viewModel.onEvent(OnboardingEvent.Seed("hello   "))
      viewModel.onDictate()
      advanceUntilIdle()
      dictation.publish(DictationState.Recognized("world"))
      advanceUntilIdle()
      assertEquals("hello world", viewModel.state.value.form.seed)
    }

  @Test
  fun `missing model opens the download dialog and confirming downloads once`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val models = FakeSpeechModels()
      val viewModel = viewModel(dictation = dictation, speechModels = models)
      advanceUntilIdle()
      viewModel.onEvent(OnboardingEvent.Seed("was"))
      viewModel.onDictate()
      advanceUntilIdle()

      dictation.publish(DictationState.Failed(DictationFailure.ModelMissing))
      advanceUntilIdle()

      assertEquals("was", viewModel.state.value.form.seed)
      assertEquals(listOf("start", "reset"), dictation.commands)
      assertTrue(viewModel.state.value.modelDownloadDialog)
      viewModel.messageEvents.test {
        expectNoEvents()
        cancelAndIgnoreRemainingEvents()
      }

      viewModel.downloadModel()
      advanceUntilIdle()
      assertEquals(1, models.downloads)
      assertFalse(viewModel.state.value.modelDownloadDialog)
    }

  @Test
  fun `declining the download dialog closes it without a download`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val models = FakeSpeechModels()
      val viewModel = viewModel(dictation = dictation, speechModels = models)
      advanceUntilIdle()
      viewModel.onDictate()
      advanceUntilIdle()

      dictation.publish(DictationState.Failed(DictationFailure.ModelMissing))
      advanceUntilIdle()
      assertTrue(viewModel.state.value.modelDownloadDialog)

      viewModel.dismissModelDownload()
      advanceUntilIdle()

      assertFalse(viewModel.state.value.modelDownloadDialog)
      assertEquals(0, models.downloads)
      viewModel.messageEvents.test {
        expectNoEvents()
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `other dictation failures report one message each`() =
    runTest(dispatcher) {
      val cases =
        listOf(
          DictationFailure.Microphone to OnboardingMessage.Microphone,
          DictationFailure.NoSpeech to OnboardingMessage.NoSpeech,
          DictationFailure.Recognition to OnboardingMessage.RecognitionFailed,
        )
      cases.forEach { (reason, expected) ->
        val dictation = FakeDictation()
        val viewModel = viewModel(dictation = dictation)
        advanceUntilIdle()
        viewModel.onDictate()
        advanceUntilIdle()

        dictation.publish(DictationState.Failed(reason))
        advanceUntilIdle()

        assertEquals(listOf("start", "reset"), dictation.commands)
        viewModel.messageEvents.test {
          assertEquals(expected, awaitItem())
          cancelAndIgnoreRemainingEvents()
        }
      }
    }

  @Test
  fun `permission denial reports one message`() =
    runTest(dispatcher) {
      val viewModel = viewModel(dictation = FakeDictation())
      advanceUntilIdle()

      viewModel.onDictationPermissionDenied()

      viewModel.messageEvents.test {
        assertEquals(OnboardingMessage.Microphone, awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `no dictation means no button and no state change`() =
    runTest(dispatcher) {
      val viewModel = viewModel()
      advanceUntilIdle()

      assertNull(viewModel.state.value.dictationButton)
      viewModel.onDictate()
      advanceUntilIdle()
      assertNull(viewModel.state.value.dictationButton)
      viewModel.messageEvents.test { expectNoEvents() }
    }

  @Test
  fun `downloading model keeps the button busy`() =
    runTest(dispatcher) {
      val models = FakeSpeechModels().apply { publish(SpeechModelState.Downloading(10L, 100L)) }
      val dictation = FakeDictation()
      val viewModel = viewModel(dictation = dictation, speechModels = models)
      advanceUntilIdle()

      assertEquals(DictationButtonState.Busy, viewModel.state.value.dictationButton)
      viewModel.onDictate()
      assertEquals(emptyList<String>(), dictation.commands)
    }

  @Test
  fun `model states publish the download status and ready clears it`() =
    runTest(dispatcher) {
      val models = FakeSpeechModels()
      val viewModel = viewModel(speechModels = models)
      advanceUntilIdle()

      models.publish(SpeechModelState.WaitingForConnection(247_000_000L))
      advanceUntilIdle()
      assertEquals(
        SpeechDownloadStatus.WaitingForConnection,
        viewModel.state.value.speechDownload,
      )

      models.publish(SpeechModelState.Downloading(40_000_000L, 247_000_000L))
      advanceUntilIdle()
      assertEquals(
        SpeechDownloadStatus.Downloading(40_000_000L, 247_000_000L),
        viewModel.state.value.speechDownload,
      )

      models.publish(SpeechModelState.Installing)
      advanceUntilIdle()
      assertEquals(SpeechDownloadStatus.Installing, viewModel.state.value.speechDownload)

      models.publish(SpeechModelState.Ready(248_000_000L))
      advanceUntilIdle()
      assertNull(viewModel.state.value.speechDownload)
    }

  @Test
  fun `a failure is shown only after this screen starts a download`() =
    runTest(dispatcher) {
      val models = FakeSpeechModels()
      val viewModel = viewModel(speechModels = models)
      advanceUntilIdle()

      models.publish(SpeechModelState.Failed(SpeechModelFailure.Network, 247_000_000L))
      advanceUntilIdle()
      assertNull(viewModel.state.value.speechDownload)

      viewModel.downloadModel()
      advanceUntilIdle()
      models.publish(SpeechModelState.Failed(SpeechModelFailure.Network, 247_000_000L))
      advanceUntilIdle()
      assertEquals(
        SpeechDownloadStatus.Failed(SpeechDownloadFailure.Network),
        viewModel.state.value.speechDownload,
      )
    }

  @Test
  fun `cancel stops the download that this screen started`() =
    runTest(dispatcher) {
      val models = FakeSpeechModels().apply { gate = CompletableDeferred() }
      val viewModel = viewModel(speechModels = models)
      advanceUntilIdle()
      viewModel.downloadModel()
      advanceUntilIdle()

      viewModel.onEvent(OnboardingEvent.CancelSpeechDownload)
      advanceUntilIdle()

      assertEquals(1, models.cancellations)
    }

  @Test
  fun `leaving about keeps a running download`() =
    runTest(dispatcher) {
      val models = FakeSpeechModels().apply { gate = CompletableDeferred() }
      val viewModel = viewModel(speechModels = models)
      advanceUntilIdle()
      viewModel.downloadModel()
      advanceUntilIdle()
      models.publish(SpeechModelState.Downloading(10L, 100L))
      advanceUntilIdle()

      viewModel.onEvent(OnboardingEvent.Next)
      viewModel.onEvent(OnboardingEvent.Back)
      advanceUntilIdle()

      assertEquals(0, models.cancellations)
      assertEquals(1, models.downloads)
      assertEquals(
        SpeechDownloadStatus.Downloading(10L, 100L),
        viewModel.state.value.speechDownload,
      )

      models.gate!!.complete(Unit)
      advanceUntilIdle()
    }

  private fun fill(
    viewModel: OnboardingViewModel,
    seed: String = "stored seed",
    frequency: Int = 2,
  ) {
    viewModel.onEvent(OnboardingEvent.Seed(seed))
    viewModel.onEvent(OnboardingEvent.Frequency(frequency))
    viewModel.onEvent(OnboardingEvent.AddPlace)
    val placeId = viewModel.state.value.form.places.last().id
    viewModel.onEvent(OnboardingEvent.PlaceName(placeId, "Gym"))
  }

  private fun TestScope.viewModel(
    deps: PreviewDeps = PreviewDeps(),
    places: PreviewPlaces = PreviewPlaces(),
    ai: PreviewAi = PreviewAi(),
    dictation: Dictation? = null,
    speechModels: SpeechModelManager? = null,
    savedState: SavedStateHandle = SavedStateHandle(),
    appScope: CoroutineScope = this,
  ) =
    OnboardingViewModel(
      defaultSeed = DEFAULT_SEED,
      profile = deps,
      places = places,
      settings = deps,
      checker = ai,
      clients = ai,
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      dictation = dictation,
      speechModels = speechModels,
      savedState = savedState,
      appScope = appScope,
    )
}
