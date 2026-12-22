package com.nullnumber1.aifit.acceptance

import android.app.AlarmManager
import android.app.Application
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Looper
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.AifitApp
import com.nullnumber1.aifit.FakeWorkoutQueries
import com.nullnumber1.aifit.WidgetUpdater
import com.nullnumber1.aifit.core.data.settings.AppearanceSettings
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.createWidgetDataSource
import com.nullnumber1.aifit.sampleWorkout
import com.nullnumber1.aifit.widget.NextWorkoutWidgetReceiver
import com.nullnumber1.aifit.widget.WidgetState
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * #631: with a pinned widget the system holds a refresh for the hours after the next local
 * midnight.
 *
 * The mechanism is open, so the tests read what the platform holds: alarms, jobs and the update
 * period of the widget provider. `DATE_CHANGED` is never sent, because the app cannot rely on it.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class WidgetMidnightRefreshAcceptanceTest {
  private val app: AifitApp
    get() = ApplicationProvider.getApplicationContext<Application>() as AifitApp

  private val alarms: AlarmManager
    get() = checkNotNull(app.getSystemService(AlarmManager::class.java))

  private val jobs: JobScheduler
    get() = checkNotNull(app.getSystemService(JobScheduler::class.java))

  private val provider: ComponentName
    get() = ComponentName(app, NextWorkoutWidgetReceiver::class.java)

  private val previousZone = TimeZone.getDefault()
  private val refreshes = AtomicInteger()

  @BeforeTest
  fun setUp() {
    TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    app.widgetUpdaterOverride = WidgetUpdater { refreshes.incrementAndGet() }
  }

  @AfterTest
  fun tearDown() {
    TimeZone.setDefault(previousZone)
  }

  @Test
  fun `a pinned widget has one refresh after the next local midnight`() {
    pin(FIRST)

    assertOneRefreshAfterMidnight("a widget is pinned")
  }

  @Test
  fun `nothing is scheduled without a widget`() {
    changeTime()
    settle()

    assertEquals(emptyList(), scheduled())
  }

  @Test
  fun `the scheduled refresh updates the widgets without a date broadcast`() {
    pin(FIRST)
    assertOneRefreshAfterMidnight("a widget is pinned")
    settle()
    refreshes.set(0)
    shadowOf(app).clearBroadcastIntents()

    if (platformRefreshes()) return
    scheduled().single().run()

    assertTrue(
      waitUntil { refreshes.get() > 0 || updateWasBroadcast() },
      "the scheduled entry ran and refreshed nothing",
    )
    assertOneRefreshAfterMidnight("the refresh of this night ran")
  }

  @Test
  fun `the last workout is one day older after midnight and gone after its deletion`() = runTest {
    val workouts = FakeWorkoutQueries()
    var now = Instant.parse("2026-12-06T23:59:00Z")
    val clock =
      object : Clock {
        override fun now(): Instant = now
      }
    val source =
      createWidgetDataSource(
        workouts = workouts,
        clock = clock,
        zone = { ZoneId.of("UTC") },
        appearance = { AppearanceSettings() },
      )
    workouts.records.value =
      listOf(
        sampleWorkout(
          id = "done",
          status = WorkoutStatus.Completed,
          completedAt = "2026-12-06T18:00:00Z",
        ),
      )
    assertEquals(WidgetState.NoNext(0), source.load().state)

    now = Instant.parse("2026-12-07T00:01:00Z")
    assertEquals(WidgetState.NoNext(1), source.load().state)

    workouts.records.value = emptyList()
    assertEquals(WidgetState.NoNext(null), source.load().state)
  }

  @Test
  fun `a time change refreshes the widgets and schedules the night again`() {
    pin(FIRST)
    assertOneRefreshAfterMidnight("a widget is pinned")
    settle()
    // An entry kept from the old clock would be for the wrong night: only a new one counts.
    dropScheduled()
    refreshes.set(0)

    changeTime()

    assertTrue(waitUntil { refreshes.get() > 0 }, "a time change did not refresh the widgets")
    assertOneRefreshAfterMidnight("the time was changed")
  }

  @Test
  fun `a time zone change refreshes the widgets and moves the refresh`() {
    pin(FIRST)
    assertOneRefreshAfterMidnight("a widget is pinned")
    settle()
    refreshes.set(0)

    changeZone("Asia/Tokyo")

    assertTrue(waitUntil { refreshes.get() > 0 }, "a zone change did not refresh the widgets")
    assertOneRefreshAfterMidnight("the time zone was changed")
  }

  @Test
  fun `the refresh is scheduled again after a reboot`() {
    pin(FIRST)
    assertOneRefreshAfterMidnight("a widget is pinned")
    settle()
    // The system forgets alarms on a reboot, then announces the boot and the pinned widgets.
    dropScheduled()

    app.sendBroadcast(Intent(Intent.ACTION_BOOT_COMPLETED).setPackage(app.packageName))
    announce(FIRST)

    assertOneRefreshAfterMidnight("the device was restarted")
  }

  @Test
  fun `scheduling again keeps one entry`() {
    pin(FIRST)
    pin(SECOND)
    changeTime()
    changeTime()
    changeZone("Asia/Tokyo")
    settle()

    assertOneRefreshAfterMidnight("several reasons to schedule came in a row")
  }

  @Test
  fun `the entry is cancelled with the last widget and returns with a new one`() {
    pin(FIRST)
    pin(SECOND)
    assertOneRefreshAfterMidnight("two widgets are pinned")

    remove(FIRST)
    settle()
    assertOneRefreshAfterMidnight("one of two widgets was removed")

    remove(SECOND)
    sendToProvider(AppWidgetManager.ACTION_APPWIDGET_DISABLED)
    assertTrue(
      waitUntil { scheduled().isEmpty() },
      "still scheduled without a widget: ${scheduled()}",
    )

    pin(THIRD)
    assertOneRefreshAfterMidnight("a widget was pinned again")
  }

  /** Pins a widget the way a launcher does, with the broadcasts of the app widget service. */
  private fun pin(id: Int) {
    shadowOf(widgets()).addBoundWidget(id, AppWidgetProviderInfo().also { it.provider = provider })
    announce(id)
  }

  private fun announce(id: Int) {
    sendToProvider(AppWidgetManager.ACTION_APPWIDGET_ENABLED)
    sendToProvider(AppWidgetManager.ACTION_APPWIDGET_UPDATE) {
      putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(id))
    }
  }

  private fun remove(id: Int) {
    // The shadow cannot forget a widget; one of another provider is not ours either.
    val other = ComponentName("synthetic.other", "synthetic.other.Widget")
    shadowOf(widgets()).addBoundWidget(id, AppWidgetProviderInfo().also { it.provider = other })
    sendToProvider(AppWidgetManager.ACTION_APPWIDGET_DELETED) {
      putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
      putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(id))
    }
  }

  private fun widgets(): AppWidgetManager = AppWidgetManager.getInstance(app)

  private fun sendToProvider(action: String, extras: Intent.() -> Unit = {}) {
    app.sendBroadcast(Intent(action).setComponent(provider).apply(extras))
    shadowOf(Looper.getMainLooper()).idle()
  }

  private fun changeTime() {
    app.sendBroadcast(Intent(Intent.ACTION_TIME_CHANGED).setPackage(app.packageName))
    shadowOf(Looper.getMainLooper()).idle()
  }

  private fun changeZone(id: String) {
    TimeZone.setDefault(TimeZone.getTimeZone(id))
    app.sendBroadcast(Intent(Intent.ACTION_TIMEZONE_CHANGED).setPackage(app.packageName))
    shadowOf(Looper.getMainLooper()).idle()
  }

  private fun updateWasBroadcast(): Boolean =
    shadowOf(app).broadcastIntents.any { it.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE }

  private fun assertOneRefreshAfterMidnight(reason: String) {
    if (platformRefreshes()) return
    val found = waitUntil { scheduled().singleOrNull()?.afterMidnight() == true }
    assertTrue(found, "expected one refresh after local midnight once $reason: ${scheduled()}")
  }

  /** The platform itself updates pinned widgets often enough, without an entry to look at. */
  private fun platformRefreshes(): Boolean {
    val info = app.packageManager.getReceiverInfo(provider, PackageManager.GET_META_DATA)
    val period =
      checkNotNull(
          info.loadXmlMetaData(app.packageManager, AppWidgetManager.META_DATA_APPWIDGET_PROVIDER),
        )
        .use { parser ->
          while (parser.name != "appwidget-provider") parser.next()
          parser.getAttributeIntValue(ANDROID_NAMESPACE, "updatePeriodMillis", 0)
        }
    return period.milliseconds.isFrequent()
  }

  /**
   * Refreshes the system holds for the coming two days. An alarm with a listener dies with the
   * process and does not count. Work without a delay is the drawing of a widget, not its schedule.
   */
  private fun scheduled(): List<Entry> {
    val now = Clock.System.now()
    val horizon = now + 2.days
    val fromAlarms =
      shadowOf(alarms).scheduledAlarms.mapNotNull { alarm ->
        // ScheduledAlarm has no public getter for the operation of an alarm.
        val operation = @Suppress("DEPRECATION") alarm.operation ?: return@mapNotNull null
        val type = alarm.getType()
        val wallClock = type == AlarmManager.RTC || type == AlarmManager.RTC_WAKEUP
        val at =
          if (wallClock) Instant.fromEpochMilliseconds(alarm.triggerAtMs)
          else now + (alarm.triggerAtMs - SystemClock.elapsedRealtime()).milliseconds
        Entry("alarm", at, frequent = false, cancel = { alarms.cancel(operation) }) {
          shadowOf(alarms).fireAlarm(alarm)
        }
      }
    val fromJobs = jobs.allPendingJobs.filter { it.isPeriodic || it.minLatencyMillis > 0 }
    return (fromAlarms + fromJobs.map { it.toEntry(now) }).filter { it.at < horizon }
  }

  private fun JobInfo.toEntry(now: Instant): Entry {
    val wait = if (isPeriodic) intervalMillis else minLatencyMillis
    return Entry(
      kind = "job",
      at = now + wait.milliseconds,
      frequent = isPeriodic && wait.milliseconds.isFrequent(),
      cancel = { jobs.cancel(id) },
    ) {
      error("setup: this test runs alarms only; extend it for the job service $service")
    }
  }

  private fun dropScheduled() {
    scheduled().forEach { it.cancel() }
    assertEquals(emptyList(), scheduled(), "setup: the entries must be gone")
  }

  private fun waitUntil(limitMs: Long = WAIT_MS, condition: () -> Boolean): Boolean {
    var waited = 0L
    while (!condition()) {
      if (waited >= limitMs) return false
      shadowOf(Looper.getMainLooper()).idle()
      runBlocking { delay(PUMP_MS) }
      waited += PUMP_MS
    }
    return true
  }

  /** Lets work that is already started finish. */
  private fun settle() {
    waitUntil(SETTLE_MS) { false }
  }

  private class Entry(
    val kind: String,
    val at: Instant,
    val frequent: Boolean,
    val cancel: () -> Unit,
    val run: () -> Unit,
  ) {
    /** The first hours of the next local day; the ticket allows an inexact mechanism. */
    fun afterMidnight(): Boolean = frequent || (at > Clock.System.now() && local().isNight())

    private fun local(): LocalDateTime =
      LocalDateTime.ofInstant(at.toJavaInstant(), ZoneId.systemDefault())

    private fun LocalDateTime.isNight(): Boolean = toLocalTime() < LocalTime.of(NIGHT_END_HOUR, 0)

    override fun toString(): String = "$kind at ${local()} ${ZoneId.systemDefault()}"
  }

  private companion object {
    const val FIRST = 631
    const val SECOND = 632
    const val THIRD = 633
    const val NIGHT_END_HOUR = 6
    const val WAIT_MS = 5_000L
    const val SETTLE_MS = 500L
    const val PUMP_MS = 25L
    const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"

    /** Often enough to come in the first hours of a day, whenever the period started. */
    fun Duration.isFrequent(): Boolean = isPositive() && this <= NIGHT_END_HOUR.hours
  }
}
